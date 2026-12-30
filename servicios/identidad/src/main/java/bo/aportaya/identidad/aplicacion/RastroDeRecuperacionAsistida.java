package bo.aportaya.identidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Cada paso de una recuperacion asistida queda en la bitacora (la escribe {@code auditoria}) en la MISMA transaccion, y el
 * que abre la espera avisa a la duena por sus canales de siempre. Solo identificadores: ni correos ni fotos.
 */
@Component
public class RastroDeRecuperacionAsistida {

    private static final String VERSION = "1";
    private static final String CANAL = "IN_APP";
    static final String EVENTO_NOTIFICABLE = "RECUPERACION_ASISTIDA_EN_ESPERA";
    static final String SIN_RESOLVER = "RECUPERACION_ASISTIDA_SIN_RESOLVER";

    enum Paso {
        VERIFICADA("identidad.persona_clave_asistida_verificada"),
        APROBADA("identidad.persona_clave_asistida_aprobada"),
        RECHAZADA("identidad.persona_clave_asistida_rechazada"),
        FRENADA("identidad.persona_clave_asistida_frenada"),
        EN_VIVO("identidad.persona_clave_asistida_en_vivo"),
        VIA_REABIERTA("identidad.persona_clave_asistida_via_reabierta");

        private final String tipo;

        Paso(String tipo) {
            this.tipo = tipo;
        }

        String tipoDeEvento() {
            return tipo;
        }
    }

    private final Outbox outbox;

    public RastroDeRecuperacionAsistida(Outbox outbox) {
        this.outbox = outbox;
    }

    void registrar(
            DSLContext dsl,
            Paso paso,
            UUID recuperacion,
            UUID duenia,
            String motivo,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        paso.tipoDeEvento(),
                        "usuario",
                        duenia,
                        Map.of(
                                "version", VERSION,
                                "accion", "RECUPERACION_ASISTIDA_" + paso.name(),
                                "actorId", ctx.usuarioId().toString(),
                                "actorRol", ctx.rol(),
                                "origen", BitacoraDeCuenta.ORIGEN_PANEL,
                                "afectadoId", duenia.toString(),
                                "motivo", motivo,
                                "ocurridoEn", ahora.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                                "recuperacionId", recuperacion.toString()),
                        traza(ctx)));
    }

    void avisarEspera(DSLContext dsl, UUID duenia, OffsetDateTime hasta, ContextoSesion ctx) {
        avisar(dsl, EVENTO_NOTIFICABLE, "RECUPERACION_EN_ESPERA", Paso.APROBADA, duenia, List.of(duenia), hasta, ctx);
    }

    /** A quien supervisa: un caso en vivo paso su plazo y nadie lo resolvio. */
    void avisarSinResolver(
            DSLContext dsl, UUID duenia, List<UUID> supervisores, OffsetDateTime vencioEn, ContextoSesion ctx) {
        avisar(dsl, SIN_RESOLVER, "RECUPERACION_SIN_RESOLVER", Paso.EN_VIVO, duenia, supervisores, vencioEn, ctx);
    }

    private void avisar(
            DSLContext dsl,
            String eventoNotificable,
            String accion,
            Paso origen,
            UUID duenia,
            List<UUID> destinatarios,
            OffsetDateTime fecha,
            ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "identidad.recuperacion_en_espera",
                        "usuario",
                        duenia,
                        Map.of(
                                "version",
                                VERSION,
                                "eventoNotificable",
                                String.valueOf(eventoNotificable),
                                "eventoOrigen",
                                origen.tipoDeEvento(),
                                "accion",
                                String.valueOf(accion),
                                "afectadoId",
                                duenia.toString(),
                                "canal",
                                CANAL,
                                "destinatarios",
                                destinatarios.stream().map(UUID::toString).toList(),
                                "habilitadaDesde",
                                fecha.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                        traza(ctx)));
    }

    private static UUID traza(ContextoSesion ctx) {
        return UUID.fromString(ctx.traza().id());
    }
}
