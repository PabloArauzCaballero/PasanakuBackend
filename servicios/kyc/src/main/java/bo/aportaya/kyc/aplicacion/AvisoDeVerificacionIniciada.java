package bo.aportaya.kyc.aplicacion;

import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * H4.S3.M4 · {@code kyc.verificacion_iniciada} por el outbox de kyc, en la MISMA transaccion que abre la verificacion
 * ({@code contratos/pactos/kyc-identidad-verificacion-iniciada.json}).
 *
 * <p>Hasta el corte, abrir la verificacion pasaba la cuenta de {@code INCOMPLETO_KYC} a {@code PENDIENTE_VERIFICACION}
 * en la misma transaccion de identidad ({@code RegistroRepositorio.pasarARevisionSiFaltabaDocumento}). La cuenta es de
 * identidad: kyc publica el hecho y identidad hace la transicion al consumirlo (idempotente por {@code event_id}). Igual
 * que {@link AvisoDeVerificacionResuelta}, el evento no lleva datos de personas: identificadores, el nivel pedido y el
 * instante.
 */
public final class AvisoDeVerificacionIniciada {

    public static final String TIPO = "kyc.verificacion_iniciada";
    public static final String AGREGADO = "verificacion_kyc";

    private final Outbox outbox;

    public AvisoDeVerificacionIniciada(Outbox outbox) {
        this.outbox = outbox;
    }

    public void emitir(
            DSLContext dsl,
            UUID verificacionId,
            UUID usuarioId,
            String nivelSolicitado,
            OffsetDateTime iniciadaEn,
            UUID correlationId) {
        outbox.emitir(dsl, evento(verificacionId, usuarioId, nivelSolicitado, iniciadaEn, correlationId));
    }

    /** El payload EXACTO del pacto: cuatro campos, sin datos de personas. */
    static EventoDominio evento(
            UUID verificacionId,
            UUID usuarioId,
            String nivelSolicitado,
            OffsetDateTime iniciadaEn,
            UUID correlationId) {
        return new EventoDominio(
                TIPO,
                AGREGADO,
                verificacionId,
                Map.of(
                        "verificacionId",
                        verificacionId.toString(),
                        "usuarioId",
                        usuarioId.toString(),
                        "nivelSolicitado",
                        nivelSolicitado,
                        "iniciadaEn",
                        iniciadaEn
                                .withOffsetSameInstant(ZoneOffset.UTC)
                                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                correlationId);
    }

    /** La traza de la peticion como {@code correlation_id}; si no es un UUID, una nueva (nunca nula). */
    public static UUID correlacionDe(bo.aportaya.plataforma.dominio.Traza traza) {
        return bo.aportaya.plataforma.dominio.Traza.canonico(traza.id())
                .map(UUID::fromString)
                .orElseGet(UUID::randomUUID);
    }
}
