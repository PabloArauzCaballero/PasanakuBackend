package bo.aportaya.identidad.aplicacion;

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
 * Lo que deja escrito que una persona recupero su clave, en la MISMA transaccion (outbox, regla 98.3.3): el hecho, la
 * bitacora que escribe {@code auditoria} y el aviso a la persona por los canales que ya tenia. Solo identificadores.
 */
@Component
public class RastroDeClaveOlvidada {

    static final String VERSION = "1";
    static final String HECHO = "identidad.persona_clave_recuperada";
    static final String ACCION = "CLAVE_RECUPERADA";
    /** Ya sembrado, con sus textos de bandeja, telefono y correo. */
    static final String EVENTO_NOTIFICABLE = "CONTRASENA_CAMBIADA";
    /** Por donde empieza el aviso; {@code notificaciones} lo manda por todos los canales que la persona tenga. */
    static final String CANAL = "IN_APP";

    private final Outbox outbox;

    public RastroDeClaveOlvidada(Outbox outbox) {
        this.outbox = outbox;
    }

    void registrar(DSLContext dsl, UUID persona, int sesionesCerradas, UUID correlacion, OffsetDateTime ahora) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "identidad.credencial_cambiada",
                        "usuario",
                        persona,
                        Map.of("usuarioId", persona.toString()),
                        correlacion));
        outbox.emitir(
                dsl,
                new EventoDominio(
                        HECHO,
                        "usuario",
                        persona,
                        Map.of(
                                "version",
                                VERSION,
                                "accion",
                                ACCION,
                                "actorId",
                                persona.toString(),
                                "actorRol",
                                BitacoraDeCuenta.ROL_DEL_TITULAR,
                                "origen",
                                BitacoraDeCuenta.ORIGEN_PUBLICO,
                                "afectadoId",
                                persona.toString(),
                                "motivo",
                                "Recuperacion por autoservicio (CU-09)",
                                "ocurridoEn",
                                ahora.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                                "sesionesCerradas",
                                sesionesCerradas),
                        correlacion));
        avisar(dsl, persona, ACCION, HECHO, correlacion);
    }

    /** «Tu contraseña cambio», tambien cuando la cambia la persona con su sesion abierta (CU-09 §3). */
    void avisarCambioPropio(DSLContext dsl, UUID persona, UUID correlacion) {
        avisar(dsl, persona, "CLAVE_CAMBIADA", "identidad.credencial_cambiada", correlacion);
    }

    private void avisar(DSLContext dsl, UUID persona, String accion, String origen, UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "identidad.aviso_de_acceso_solicitado",
                        "usuario",
                        persona,
                        Map.of(
                                "version", VERSION,
                                "eventoNotificable", EVENTO_NOTIFICABLE,
                                "eventoOrigen", origen,
                                "accion", accion,
                                "afectadoId", persona.toString(),
                                "canal", CANAL,
                                "destinatarios", List.of(persona.toString())),
                        correlacion));
    }
}
