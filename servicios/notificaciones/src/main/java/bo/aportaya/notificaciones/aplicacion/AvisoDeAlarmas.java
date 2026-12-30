package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 173 · el correo de las alarmas criticas a los superusuarios de sistemas, que pide identidad con
 * {@code identidad.aviso_a_superusuarios_solicitado}. Un correo por persona con todas las alarmas del pedido. No es de la
 * categoria SEGURIDAD ni compite con los avisos a las personas: tiene su parte del cupo de correo, y con ella llena espera.
 *
 * <p>Como {@link AvisoDeAccesoDeOperador}: el {@code event_id} se registra en la misma transaccion y la segunda entrega no
 * manda nada. A quien no tiene un correo comprobado no le sale, y queda SUPRIMIDA con su motivo.
 */
@Service
public class AvisoDeAlarmas {

    public static final String TIPO_DEL_EVENTO = "identidad.aviso_a_superusuarios_solicitado";
    static final String EVENTO_NOTIFICABLE = "ALARMA_CRITICA_DEL_SISTEMA";
    static final String PLANTILLA = "ALARMA_CRITICA_DEL_SISTEMA_CORREO";
    static final String PLANTILLA_RESERVADA = "ALARMA_RESERVADA_CORREO";
    /** No es ninguna alarma: el evaluador la usa para decir que hay una reservada, sin su codigo. Va en un correo aparte. */
    private static final String RESERVADA = "ALR-00";

    static final String CANAL = "CORREO";
    static final String CONSUMIDOR = "notificaciones.aviso_de_alarmas";
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000173");

    private static final Map<String, String> SITUACIONES =
            Map.of("DISPARADA", "empezó", "SIGUE", "sigue sin resolverse", "RESUELTA", "se resolvió");

    /** @param prueba la pidio alguien para ver si llega. Lo dice el pedido, no el numero de la alarma. */
    public record Alarma(String codigo, String situacion, boolean prueba) {
        public Alarma {
            if (codigo == null || !codigo.matches("ALR-[0-9]{1,4}")) {
                throw new IllegalArgumentException("codigo de alarma invalido");
            }
            if (situacion == null || !SITUACIONES.containsKey(situacion)) {
                throw new IllegalArgumentException("situacion de alarma desconocida");
            }
        }
    }

    public record Aviso(List<Alarma> alarmas, List<UUID> destinatarios, UUID correlacion) {
        public Aviso {
            Objects.requireNonNull(correlacion, "correlacion");
            if (alarmas == null || alarmas.isEmpty() || alarmas.size() > 20) {
                throw new IllegalArgumentException("el aviso no trae alarmas (o trae mas de 20)");
            }
            if (destinatarios == null || destinatarios.isEmpty() || destinatarios.size() > 50) {
                throw new IllegalArgumentException("el aviso no trae destinatarios (o trae mas de 50)");
            }
            alarmas = List.copyOf(alarmas);
            destinatarios = List.copyOf(destinatarios.stream().distinct().toList());
        }
    }

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion despacho;
    private final Consumidos consumidos = new Consumidos("notificaciones");

    public AvisoDeAlarmas(Datos datos, NotificacionRepositorio notificaciones, CU80DespacharNotificacion despacho) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.despacho = despacho;
    }

    /** @return {@code false} si ese evento ya se habia despachado */
    @Transactional
    public boolean registrar(UUID eventoId, Aviso aviso) {
        Objects.requireNonNull(eventoId, "eventoId");
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(aviso.correlacion().toString()));
        UUID evento = datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return null;
            }
            return notificaciones
                    .eventoPorTipo(dsl, EVENTO_NOTIFICABLE)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(80, 1), "El evento " + EVENTO_NOTIFICABLE + " no esta en el catalogo."));
        });
        if (evento == null) {
            return false;
        }
        var reservadas = aviso.alarmas().stream()
                .filter(a -> RESERVADA.equals(a.codigo()))
                .toList();
        var comunes =
                aviso.alarmas().stream().filter(a -> !reservadas.contains(a)).toList();
        for (UUID destinatario : aviso.destinatarios()) {
            String clave = eventoId + ":" + destinatario;
            if (!comunes.isEmpty()) {
                mandar(evento, destinatario, PLANTILLA, Map.of("alarmas", legible(comunes)), clave, ctx);
            }
            if (!reservadas.isEmpty()) {
                var texto = Map.of("aviso", sinRevelar(reservadas));
                mandar(evento, destinatario, PLANTILLA_RESERVADA, texto, clave + ":reservada", ctx);
            }
        }
        return true;
    }

    private void mandar(
            UUID evento,
            UUID quien,
            String plantilla,
            Map<String, String> datosDelTexto,
            String clave,
            ContextoSesion ctx) {
        despacho.ejecutar(new EntradaDespacho(evento, quien, CANAL, plantilla, datosDelTexto, true, clave), ctx);
    }

    /** Fuera de Cumplimiento no se dice cual es ni cuantas hay. */
    static String sinRevelar(List<Alarma> todas) {
        // Una prueba junto con una de verdad no la tapa ni la cambia.
        var reservadas = todas.stream().filter(a -> !a.prueba()).toList();
        if (reservadas.isEmpty()) {
            return "Es una prueba del aviso reservado de Cumplimiento: no pasó nada.";
        }
        boolean resueltas = reservadas.stream().allMatch(a -> "RESUELTA".equals(a.situacion()));
        return resueltas
                ? "Ya no hay alarmas reservadas de Cumplimiento sin atender."
                : "Hay una alarma reservada de Cumplimiento sin atender.";
    }

    /** «ALR-16 (empezó), ALR-07 (se resolvió)». La prueba a pedido se dice prueba: que nadie salga corriendo. */
    static String legible(List<Alarma> alarmas) {
        return alarmas.stream()
                .map(a -> a.codigo() + " ("
                        + (a.prueba() ? "es una prueba: no pasó nada" : SITUACIONES.get(a.situacion()))
                        + ")")
                .collect(Collectors.joining(", "));
    }
}
