package bo.aportaya.identidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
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

    enum Paso {
        VERIFICADA("identidad.persona_clave_asistida_verificada"),
        APROBADA("identidad.persona_clave_asistida_aprobada"),
        RECHAZADA("identidad.persona_clave_asistida_rechazada"),
        FRENADA("identidad.persona_clave_asistida_frenada");

        private final String tipo;

        Paso(String tipo) {
            this.tipo = tipo;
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
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("version", VERSION);
        carga.put("accion", "RECUPERACION_ASISTIDA_" + paso.name());
        carga.put("actorId", ctx.usuarioId().toString());
        carga.put("actorRol", ctx.rol());
        carga.put("origen", BitacoraDeCuenta.ORIGEN_PANEL);
        carga.put("afectadoId", duenia.toString());
        carga.put("motivo", motivo);
        carga.put("ocurridoEn", ahora.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        carga.put("recuperacionId", recuperacion.toString());
        outbox.emitir(dsl, new EventoDominio(paso.tipo, "usuario", duenia, carga, traza(ctx)));
    }

    void avisarEspera(DSLContext dsl, UUID duenia, OffsetDateTime hasta, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "identidad.aviso_de_acceso_solicitado",
                        "usuario",
                        duenia,
                        Map.of(
                                "version",
                                VERSION,
                                "eventoNotificable",
                                EVENTO_NOTIFICABLE,
                                "eventoOrigen",
                                Paso.APROBADA.tipo,
                                "accion",
                                "RECUPERACION_EN_ESPERA",
                                "afectadoId",
                                duenia.toString(),
                                "canal",
                                CANAL,
                                "destinatarios",
                                List.of(duenia.toString()),
                                "habilitadaDesde",
                                hasta.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                        traza(ctx)));
    }

    private static UUID traza(ContextoSesion ctx) {
        return UUID.fromString(ctx.traza().id());
    }
}
