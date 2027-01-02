package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.EscaleraDeRecordatorios;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos.Obligacion;
import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H1.S4.M3 (D-16) · recordatorios de aporte SIN evento «cuota generada»: un trabajo diario le pregunta a {@code aportes}
 * las obligaciones abiertas cuyo vencimiento cae en la ventana de la escalera ({@code programacion_recordatorio}), y a
 * {@code grupos} quién es el titular y cómo se llama el grupo. Hoy toca un escalón ⇒ un aviso por canal:
 * {@code PREVIO}/{@code VENCIMIENTO} → {@code APORTE_POR_VENCER}; {@code GRACIA}/{@code POST_GRACIA} →
 * {@code APORTE_VENCIDO} (los escalones y su lectura del desfase son los de CU-81).
 *
 * <p><b>Idempotente:</b> la clave de cada aviso es {@code <TIPO>:<obligacion>:<escalón>:<canal>}; correrlo dos veces
 * el mismo día (o en dos réplicas) deja un aviso. Sin escalera cargada no sale nada: no se inventa una por omisión
 * (AP-CU81-02). Las consultas a los dueños van fuera de las transacciones. Contexto: el del sistema, con su traza.
 *
 * <p><b>Degradación declarada:</b> aportes caído ⇒ la vuelta se corta y la próxima lo reintenta (lo ya avisado no se
 * repite); un grupo o una cuota que falla queda contado y las demás siguen.
 */
@Service
public class RecordatoriosDeAportes {

    public static final String POR_VENCER = "APORTE_POR_VENCER";
    public static final String VENCIDO = "APORTE_VENCIDO";
    static final int PAGINA = 60;

    private static final Logger BITACORA = LoggerFactory.getLogger(RecordatoriosDeAportes.class);
    private static final List<Canal> CANALES = Canal.encendidosPorOmision().stream()
            .sorted(Comparator.comparing(Canal::name))
            .toList();

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final ProgramacionRepositorio programaciones;
    private final CU80DespacharNotificacion cu80;
    private final AportesParaAvisos aportes;
    private final GruposParaAvisos grupos;
    private final ProveedorDePush push;
    private final LocalTime ultimaVuelta;
    private final TransactionTemplate transaccion;

    public RecordatoriosDeAportes(
            Datos datos,
            NotificacionRepositorio notificaciones,
            ProgramacionRepositorio programaciones,
            CU80DespacharNotificacion cu80,
            AportesParaAvisos aportes,
            GruposParaAvisos grupos,
            PlatformTransactionManager transacciones,
            ProveedorDePush push,
            @Value("${aportaya.notificaciones.recordatorios-de-aportes.cron}") String cron) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.programaciones = programaciones;
        this.cu80 = cu80;
        this.aportes = aportes;
        this.grupos = grupos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.push = push;
        this.ultimaVuelta = ultimaVueltaDe(cron);
    }

    /** La ultima hora del dia en que corre el trabajo: un escalon pedido mas tarde no saldria nunca. */
    private static LocalTime ultimaVueltaDe(String cron) {
        var vueltas = CronExpression.parse(cron);
        LocalDate dia = LocalDate.of(2000, 1, 3);
        LocalTime ultima = LocalTime.MIN;
        for (var t = vueltas.next(dia.atStartOfDay().minusSeconds(1));
                t != null && t.toLocalDate().equals(dia);
                t = vueltas.next(t)) {
            ultima = t.toLocalTime();
        }
        return ultima;
    }

    public Resumen ejecutar(LocalDateTime ahora, ContextoSesion ctx) {
        LocalDate hoy = ahora.toLocalDate();
        UUID correlacion = UUID.fromString(ctx.traza().id());
        Optional<int[]> rango = enTransaccion(ctx, programaciones::rango);
        if (rango.isEmpty()) {
            BITACORA.info("recordatorios {}: sin escalera activa; no se avisa", hoy);
            return new Resumen(Estado.SIN_ESCALERA, 0, 0, 0, 0, 0);
        }
        // Un escalón de desfase d cae hoy si vencimiento + d = hoy: vencimiento en [hoy - max, hoy - min].
        LocalDate desde = hoy.minusDays(rango.get()[1]);
        LocalDate hasta = hoy.minusDays(rango.get()[0]);
        var vuelta = new Vuelta(ahora, ctx, correlacion);
        AportesParaAvisos.Cursor cursor = null;
        Estado estado = Estado.COMPLETO;
        try {
            do {
                var pagina = aportes.abiertas(desde, hasta, cursor, PAGINA, correlacion);
                vuelta.revisadas += pagina.ilegibles();
                vuelta.fallos += pagina.ilegibles();
                pagina.obligaciones().forEach(vuelta::revisar);
                cursor = pagina.siguiente();
            } while (cursor != null);
        } catch (DuenoNoDisponible | RespuestaFueraDeContrato aportesNoContesto) {
            BITACORA.warn("recordatorios {}: vuelta cortada ({})", hoy, aportesNoContesto.getMessage());
            estado = Estado.CORTADO;
        }
        var resumen = new Resumen(
                estado, vuelta.revisadas, vuelta.conAviso, vuelta.sinTitular, vuelta.conGruposCaido, vuelta.fallos);
        BITACORA.info("recordatorios {}: {}", hoy, resumen);
        return resumen;
    }

    /** Lo que se lleva contado en una vuelta. Un grupo o una cuota que falla no frena a las demas. */
    private final class Vuelta {
        private final LocalDateTime ahora;
        private final ContextoSesion ctx;
        private final UUID correlacion;
        private final Map<UUID, Optional<GruposParaAvisos.Grupo>> grupoDe = new HashMap<>();
        private final Set<UUID> gruposSinRespuesta = new HashSet<>();
        private int revisadas;
        private int conAviso;
        private int sinTitular;
        private int conGruposCaido;
        private int fallos;

        private Vuelta(LocalDateTime ahora, ContextoSesion ctx, UUID correlacion) {
            this.ahora = ahora;
            this.ctx = ctx;
            this.correlacion = correlacion;
        }

        private void revisar(Obligacion obligacion) {
            revisadas++;
            UUID grupoId = obligacion.grupoId();
            Optional<GruposParaAvisos.Grupo> grupo = Optional.empty();
            if (!gruposSinRespuesta.contains(grupoId)) {
                try {
                    grupo = grupoDe.computeIfAbsent(grupoId, g -> grupos.grupo(g, correlacion));
                } catch (RuntimeException caido) {
                    gruposSinRespuesta.add(grupoId);
                    BITACORA.warn(
                            "grupo {}: no se pudo consultar ({})",
                            grupoId,
                            caido.getClass().getSimpleName());
                }
            }
            if (gruposSinRespuesta.contains(grupoId)) {
                conGruposCaido++;
                return;
            }
            if (grupo.map(GruposParaAvisos.Grupo::cancelado).orElse(false)) {
                return;
            }
            var titular = grupo.flatMap(g -> g.delParticipante(obligacion.participanteId()));
            if (titular.isEmpty()) {
                BITACORA.info("obligacion {}: grupos no da su titular; no se avisa", obligacion.obligacionId());
                sinTitular++;
                return;
            }
            try {
                if (avisar(obligacion, grupo.get().nombre(), titular.get().usuarioId(), ahora, ctx)) {
                    conAviso++;
                }
            } catch (RuntimeException fallo) {
                fallos++;
                BITACORA.error(
                        "obligacion {}: no se pudo preparar su aviso ({}: {})",
                        obligacion.obligacionId(),
                        fallo.getClass().getSimpleName(),
                        fallo instanceof EscaleraRechazada ? fallo.getMessage() : "ver el servicio");
            }
        }
    }

    /** {@code true} si hoy le toca un escalón; los avisos los deja CU-80 (idempotente por clave). */
    private boolean avisar(Obligacion obligacion, String grupo, UUID usuario, LocalDateTime ahora, ContextoSesion ctx) {
        return enTransaccion(ctx, dsl -> {
            var escalera =
                    CU81ProgramarRecordatorios.vigentesDe(programaciones.para(dsl, Optional.of(obligacion.grupoId())));
            escalera.forEach(this::exigirQueSeRespete);
            LocalDate hoy = ahora.toLocalDate();
            var fila = escalera.stream()
                    .filter(e -> obligacion
                            .fechaLimitePago()
                            .plusDays(e.desfaseDias())
                            .equals(hoy))
                    .filter(e -> !ahora.toLocalTime().isBefore(e.horaEnvio()))
                    .findFirst();
            if (fila.isEmpty()) {
                return false;
            }
            var escalon = EscaleraDeRecordatorios.escalonDe(fila.get().desfaseDias());
            String tipo = tipoDe(escalon);
            UUID evento = notificaciones
                    .eventoPorTipo(dsl, tipo)
                    .orElseThrow(() -> new IllegalStateException("El catalogo no tiene el evento " + tipo + " activo"));
            List<String> permitidos = notificaciones
                    .evento(dsl, evento)
                    .map(NotificacionRepositorio.Evento::canalesPermitidos)
                    .orElse(List.of());
            var variables = VariablesDelAviso.recordatorioDeAporte(
                    obligacion.saldoPendiente(), obligacion.moneda(), grupo, obligacion.fechaLimitePago());
            // R12-22: un aviso por canal permitido, preparado, y el hecho confirmado una vez: IN_APP (bandeja, D-15) y
            // SOLO el primer externo viable de la `cadena_respaldo`; los demas quedan de respaldo (como
            // AvisosDelCiclo). Un push simulado no le llega a nadie: no se prepara, para que siga el correo.
            String hecho = tipo + ":" + obligacion.obligacionId() + ":" + escalon + ":"
                    + fila.get().desfaseDias() + ":";
            for (Canal canal : CANALES) {
                if (permitidos.contains(canal.name()) && !(canal == Canal.PUSH && push.simulado())) {
                    cu80.prepararEn(
                            dsl,
                            new EntradaDespacho(
                                    evento,
                                    usuario,
                                    canal.name(),
                                    tipo + "_" + canal.name(),
                                    variables,
                                    false,
                                    hecho + canal.name()),
                            ctx);
                }
            }
            cu80.confirmarEn(dsl, hecho, ctx);
            return true;
        });
    }

    private static String tipoDe(EscaleraDeRecordatorios.Escalon escalon) {
        return switch (escalon) {
            case PREVIO, VENCIMIENTO -> POR_VENCER;
            case GRACIA, POST_GRACIA -> VENCIDO;
        };
    }

    /** Una fila que el trabajo no sabe cumplir se rechaza: ignorar parte de ella seria avisar distinto de lo pedido. */
    private void exigirQueSeRespete(ProgramacionRepositorio.Escalon fila) {
        String motivo = null;
        if (fila.repetirCada() != null || fila.maxRepeticiones() != 1) {
            motivo = "las repeticiones no estan implementadas (max_repeticiones 1 y sin repetir_cada)";
        } else if (!"SIEMPRE".equals(fila.condicion())) {
            motivo = "la unica condicion implementada es SIEMPRE";
        } else if (fila.horaEnvio().isAfter(ultimaVuelta)) {
            motivo = "hora_envio es posterior a la ultima vuelta del dia (" + ultimaVuelta + ")";
        } else if (!tipoDe(EscaleraDeRecordatorios.escalonDe(fila.desfaseDias()))
                .equals(fila.tipoDeEvento())) {
            motivo = "el evento de la fila no es el que corresponde a su desfase";
        }
        if (motivo != null) {
            throw new EscaleraRechazada("programacion_recordatorio " + fila.id() + ": " + motivo);
        }
    }

    private static final class EscaleraRechazada extends IllegalStateException {
        private EscaleraRechazada(String mensaje) {
            super(mensaje);
        }
    }

    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return transaccion.execute(estado -> datos.conContexto(ctx, trabajo));
    }

    public enum Estado {
        COMPLETO,
        CORTADO,
        SIN_ESCALERA
    }

    public record Resumen(Estado estado, int revisadas, int conAviso, int sinTitular, int conGruposCaido, int fallos) {

        /** Recorrio todo y nada quedo sin procesar por una falla. */
        public boolean limpia() {
            return estado == Estado.COMPLETO && conGruposCaido == 0 && fallos == 0;
        }
    }
}
