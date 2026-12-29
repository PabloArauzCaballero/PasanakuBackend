package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.dominio.AprobadaVigente;
import bo.aportaya.kyc.infraestructura.ResolucionRepositorio.Resolucion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * H4.S3.M4 · {@code kyc.verificacion_resuelta} por el outbox de kyc, en la MISMA transaccion que escribe la decision
 * ({@code contratos/pactos/kyc-identidad-verificacion-resuelta.json}, AMB-F7).
 *
 * <p>Hasta el corte, la aprobacion activaba la cuenta dentro de la misma transaccion de identidad
 * ({@code RevisionRepositorio.java:195-235}). Separados los servicios, esa transaccion ya no existe: kyc publica el
 * hecho y identidad, duena de la cuenta, la activa al consumirlo (idempotente por {@code event_id}). El evento no lleva
 * datos de personas: identificadores, la decision y el nivel que la decision otorga.
 *
 * <p>{@code nivelKyc} es de kyc (AMB-F7): es el nivel que la verificacion otorga, con la misma regla que tenia
 * identidad (AVANZADO se publica como COMPLETO, que es el valor del catalogo de la cuenta). Una verificacion rechazada no
 * otorga nivel: {@code NINGUNO}, valor que ya existe en ese catalogo ({@code ck_usuario_nivel_kyc}).
 */
public final class AvisoDeVerificacionResuelta {

    public static final String TIPO = "kyc.verificacion_resuelta";
    public static final String AGREGADO = "verificacion_kyc";

    private final Outbox outbox;

    public AvisoDeVerificacionResuelta(Outbox outbox) {
        this.outbox = outbox;
    }

    public void emitir(
            DSLContext dsl, Resolucion resolucion, UUID revisadaPor, OffsetDateTime resueltaEn, UUID correlationId) {
        outbox.emitir(dsl, evento(resolucion, revisadaPor, resueltaEn, correlationId));
    }

    /**
     * El payload EXACTO del pacto, sin datos de personas. {@code primeraAprobacionEn} va solo si la persona tiene alguna
     * aprobacion: con el, cumplimiento distingue un alta de la renovacion de alguien que ya operaba (condicion 125).
     */
    static EventoDominio evento(Resolucion r, UUID revisadaPor, OffsetDateTime resueltaEn, UUID correlationId) {
        // Dos cargas literales y no un `put` con condicion: `registrar_esquemas.py` solo lee las literales.
        if (r.primeraAprobacion().isEmpty()) {
            return new EventoDominio(
                    TIPO,
                    AGREGADO,
                    r.verificacionId(),
                    Map.of(
                            "verificacionId", r.verificacionId().toString(),
                            "usuarioId", r.usuarioId().toString(),
                            "decision", String.valueOf(r.estado()),
                            "nivelKyc", String.valueOf(nivelOtorgado(r)),
                            "revisadaPor", revisadaPor.toString(),
                            "resueltaEn", enUtc(resueltaEn)),
                    correlationId);
        }
        return new EventoDominio(
                TIPO,
                AGREGADO,
                r.verificacionId(),
                Map.of(
                        "verificacionId", r.verificacionId().toString(),
                        "usuarioId", r.usuarioId().toString(),
                        "decision", String.valueOf(r.estado()),
                        "nivelKyc", String.valueOf(nivelOtorgado(r)),
                        "revisadaPor", revisadaPor.toString(),
                        "resueltaEn", enUtc(resueltaEn),
                        "primeraAprobacionEn", enUtc(r.primeraAprobacion().get())),
                correlationId);
    }

    private static String enUtc(OffsetDateTime cuando) {
        return cuando.withOffsetSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    static String nivelOtorgado(Resolucion r) {
        if (!"APROBADA".equals(r.estado())) {
            return "NINGUNO";
        }
        return AprobadaVigente.nivelOtorgado(r.nivelSolicitado());
    }
}
