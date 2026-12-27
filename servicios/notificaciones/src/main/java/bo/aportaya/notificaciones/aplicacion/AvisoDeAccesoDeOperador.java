package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * B-06 · el aviso por correo de un cambio de acceso de operador (CU-08, GU-05; CU-80). Identidad lo pide con el evento
 * {@code identidad.aviso_de_acceso_solicitado} (forma v1, contrato en CU-08 «Contrato de eventos»): el afectado y los
 * oficiales de cumplimiento vigentes, por CORREO, sin datos de contacto en la carga.
 *
 * <p>Una sola unidad: el {@code event_id} se registra en {@code notificaciones.evento_consumido} y cada destinatario se
 * despacha por CU-80 en la MISMA transaccion. La entrega de Kafka es al menos una vez: el segundo intento con el mismo
 * {@code event_id} no despacha nada (DUPLICADO), y si algo falla en el medio se deshace todo y el reintento empieza de
 * cero. Ademas cada notificacion lleva la clave {@code event_id:destinatario}, que la base hace unica.
 *
 * <p>Lo que no sale (correo sin verificar, supresion, canal apagado) no es un error: CU-80 lo deja como SUPRIMIDA con su
 * motivo en el outbox.
 */
@Service
public class AvisoDeAccesoDeOperador {

    public static final String TIPO_DEL_EVENTO = "identidad.aviso_de_acceso_solicitado";
    /** El mismo sobre, con la fecha en que se habilita (CU-09 §4b). */
    public static final String TIPO_EN_ESPERA = "identidad.recuperacion_en_espera";

    static final String EVENTO_NOTIFICABLE = "ACCESO_DE_OPERADOR_CAMBIADO";
    static final String PLANTILLA = "ACCESO_DE_OPERADOR_CAMBIADO_CORREO";
    /** A cumplimiento: que cambio el acceso de OTRA persona. Con el mismo texto creian que habian tocado el suyo. */
    static final String PLANTILLA_DE_OTRO = "ACCESO_DE_OTRO_OPERADOR_CAMBIADO_CORREO";

    /**
     * F1.L4.M13: el mismo sobre v1 sirve para avisarle a una persona que alguien intento abrir una cuenta con sus datos
     * (sin variables en la plantilla: no se repite ningun dato). Un tipo notificable fuera de los conocidos se RECHAZA.
     */
    static final String EVENTO_ALTA_AJENA = "ALTA_CON_TUS_DATOS_INTENTADA";

    static final String PLANTILLA_ALTA_AJENA = "ALTA_CON_TUS_DATOS_INTENTADA_CORREO";
    static final String CANAL = "CORREO";
    /**
     * CU-09 §4-§5: la persona recupero su clave. El mismo sobre v1; sale por TODOS los canales que ya tenia y no por el
     * primero que ande, porque quien tomo uno de ellos puede ser quien la cambio (NIST SP 800-63B-4 §4.6).
     */
    static final String EVENTO_CLAVE = "CONTRASENA_CAMBIADA";

    /** CU-04 §2a: varias claves equivocadas. Tambien por todos los canales, y por el mismo motivo. */
    static final String EVENTO_INTENTOS = "INTENTOS_DE_INGRESO";

    static final String CANAL_DE_LA_CLAVE = "IN_APP";
    /** CU-09 §4b: el equipo aprobo devolverle la cuenta a quien la pidio con otro correo; la duena puede frenarlo. */
    static final String EVENTO_ESPERA = "RECUPERACION_ASISTIDA_EN_ESPERA";
    /** CU-09 §4b: a quien supervisa, un caso en vivo que el equipo no resolvio en plazo. */
    static final String EVENTO_SIN_RESOLVER = "RECUPERACION_ASISTIDA_SIN_RESOLVER";

    private static final java.util.Set<String> POR_TODOS_LOS_CANALES =
            java.util.Set.of(EVENTO_CLAVE, EVENTO_INTENTOS, EVENTO_ESPERA, EVENTO_SIN_RESOLVER);
    private static final java.util.Set<String> CON_FECHA = java.util.Set.of(EVENTO_ESPERA, EVENTO_SIN_RESOLVER);
    private static final List<String> CANALES_DE_LA_CLAVE = List.of("IN_APP", "PUSH", "CORREO");
    private static final Map<String, String> DESDE_DONDE = Map.of(
            "CLAVE_RECUPERADA", "la app, con un código enviado a tu correo",
            "CLAVE_CAMBIADA", "la app, con tu contraseña anterior");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    static final String CONSUMIDOR = "notificaciones.aviso_de_acceso";
    /** El proceso del sistema que actua: el consumidor del aviso de acceso (B-06). */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000806");

    public enum Resultado {
        DESPACHADO,
        DUPLICADO
    }

    /**
     * La carga v1 ya leida. Se valida al construirla: un aviso que no es de esta version, de este evento notificable o
     * de este canal se RECHAZA sin consumir (no se adivina que quiso decir el productor).
     */
    public record Aviso(
            String accion,
            UUID afectadoId,
            List<UUID> destinatarios,
            UUID correlacion,
            String eventoNotificable,
            java.time.OffsetDateTime habilitadaDesde) {
        public Aviso(
                String accion, UUID afectadoId, List<UUID> destinatarios, UUID correlacion, String eventoNotificable) {
            this(accion, afectadoId, destinatarios, correlacion, eventoNotificable, null);
        }

        public Aviso(String accion, UUID afectadoId, List<UUID> destinatarios, UUID correlacion) {
            this(accion, afectadoId, destinatarios, correlacion, EVENTO_NOTIFICABLE);
        }

        public Aviso {
            Objects.requireNonNull(afectadoId, "afectadoId");
            Objects.requireNonNull(correlacion, "correlacion");
            if (!EVENTO_NOTIFICABLE.equals(eventoNotificable)
                    && !EVENTO_ALTA_AJENA.equals(eventoNotificable)
                    && !POR_TODOS_LOS_CANALES.contains(eventoNotificable)) {
                throw new IllegalArgumentException("evento notificable inesperado: " + eventoNotificable);
            }
            if (CON_FECHA.contains(eventoNotificable) && habilitadaDesde == null) {
                throw new IllegalArgumentException("el aviso de recuperacion no dice desde cuando");
            }
            if (accion == null || !accion.matches("[A-Z][A-Z_]{0,59}")) {
                throw new IllegalArgumentException("accion invalida");
            }
            if (destinatarios == null || destinatarios.isEmpty() || destinatarios.size() > 50) {
                throw new IllegalArgumentException("el aviso no trae destinatarios (o trae mas de 50)");
            }
            destinatarios = List.copyOf(destinatarios.stream().distinct().toList());
        }

        /** Valida el sobre v1 y arma el aviso. */
        public static Aviso deV1(
                String version,
                String eventoNotificable,
                String canal,
                String accion,
                UUID afectadoId,
                List<UUID> destinatarios,
                UUID correlacion) {
            return deV1(version, eventoNotificable, canal, accion, afectadoId, destinatarios, correlacion, null);
        }

        /** Con {@code habilitadaDesde}, que solo trae el aviso de una recuperacion en espera. */
        public static Aviso deV1(
                String version,
                String eventoNotificable,
                String canal,
                String accion,
                UUID afectadoId,
                List<UUID> destinatarios,
                UUID correlacion,
                java.time.OffsetDateTime habilitadaDesde) {
            if (!"1".equals(version)) {
                throw new IllegalArgumentException("version del aviso no soportada: " + version);
            }
            if (!(POR_TODOS_LOS_CANALES.contains(eventoNotificable) ? CANAL_DE_LA_CLAVE : CANAL).equals(canal)) {
                throw new IllegalArgumentException("canal inesperado: " + canal);
            }
            return new Aviso(accion, afectadoId, destinatarios, correlacion, eventoNotificable, habilitadaDesde);
        }
    }

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion despacho;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("notificaciones");

    public AvisoDeAccesoDeOperador(
            Datos datos, NotificacionRepositorio notificaciones, CU80DespacharNotificacion despacho, Reloj reloj) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.despacho = despacho;
        this.reloj = reloj;
    }

    @Transactional
    public Resultado registrar(UUID eventoId, Aviso aviso) {
        Objects.requireNonNull(eventoId, "eventoId");
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(aviso.correlacion().toString()));
        UUID evento = datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return null;
            }
            return notificaciones
                    .eventoPorTipo(dsl, aviso.eventoNotificable())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(80, 1),
                            "El evento " + aviso.eventoNotificable() + " no esta en el catalogo."));
        });
        if (evento == null) {
            return Resultado.DUPLICADO;
        }
        if (POR_TODOS_LOS_CANALES.contains(aviso.eventoNotificable())) {
            avisarPorTodosLosCanales(eventoId, evento, aviso, ctx);
            return Resultado.DESPACHADO;
        }
        for (UUID destinatario : aviso.destinatarios()) {
            if (EVENTO_ALTA_AJENA.equals(aviso.eventoNotificable())) {
                // Primero en su bandeja: sin el correo verificado, el correo no sale y no le quedaba ningun aviso.
                despacho.ejecutar(
                        new EntradaDespacho(
                                evento,
                                destinatario,
                                "IN_APP",
                                EVENTO_ALTA_AJENA + "_IN_APP",
                                Map.of(),
                                true,
                                eventoId + ":" + destinatario + ":IN_APP"),
                        ctx);
            }
            despacho.ejecutar(
                    new EntradaDespacho(
                            evento,
                            destinatario,
                            CANAL,
                            plantillaPara(aviso, destinatario),
                            EVENTO_ALTA_AJENA.equals(aviso.eventoNotificable())
                                    ? Map.of()
                                    : Map.of("accion", legible(aviso.accion())),
                            true,
                            eventoId + ":" + destinatario),
                    ctx);
        }
        return Resultado.DESPACHADO;
    }

    private static String plantillaPara(Aviso aviso, UUID destinatario) {
        if (EVENTO_ALTA_AJENA.equals(aviso.eventoNotificable())) {
            return PLANTILLA_ALTA_AJENA;
        }
        return aviso.afectadoId().equals(destinatario) ? PLANTILLA : PLANTILLA_DE_OTRO;
    }

    /** Los que dicen una fecha usan la del aviso; los demas, la de ahora. */
    private Map<String, String> variablesDe(Aviso aviso) {
        if (CON_FECHA.contains(aviso.eventoNotificable())) {
            return Map.of("fecha_hora", FECHA.format(aviso.habilitadaDesde().atZoneSameInstant(Reloj.ZONA)));
        }
        String cuando = FECHA.format(reloj.ahora().atZone(Reloj.ZONA));
        return EVENTO_INTENTOS.equals(aviso.eventoNotificable())
                ? Map.of("fecha_hora", cuando)
                : Map.of("fecha_hora", cuando, "dispositivo", DESDE_DONDE.getOrDefault(aviso.accion(), "la app"));
    }

    private void avisarPorTodosLosCanales(UUID eventoId, UUID evento, Aviso aviso, ContextoSesion ctx) {
        Map<String, String> variables = variablesDe(aviso);
        for (UUID destinatario : aviso.destinatarios()) {
            for (String canal : CANALES_DE_LA_CLAVE) {
                despacho.ejecutar(
                        new EntradaDespacho(
                                evento,
                                destinatario,
                                canal,
                                aviso.eventoNotificable() + "_" + canal,
                                variables,
                                true,
                                eventoId + ":" + destinatario + ":" + canal),
                        ctx);
            }
        }
    }

    /** {@code ROL_ASIGNADO} → «rol asignado». Sin traducir el codigo: solo se lo vuelve legible. */
    static String legible(String accion) {
        return accion.replace('_', ' ').toLowerCase(Locale.ROOT);
    }
}
