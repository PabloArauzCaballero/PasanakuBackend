package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio.Liberada;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * El cuerpo de {@code nucleo_financiero.retencion_liberada} / {@code retencion_ejecutada} (contrato 1.9.0, CORR-C H5):
 * lo que quien motivo la retencion necesita para cerrar lo suyo (la compra a un aliado), sin datos de la persona.
 */
final class CuerpoDelCierre {

    private CuerpoDelCierre() {}

    /** El cuerpo del cierre: identificadores y el importe, nunca datos de la persona (regla 90.2.1). */
    static Map<String, Object> de(
            UUID retencionId,
            UUID cuentaId,
            String monto,
            String motivo,
            Optional<String> referenciaTipo,
            Optional<UUID> referenciaId,
            OffsetDateTime cuando) {
        var cuerpo = new java.util.LinkedHashMap<String, Object>();
        cuerpo.put("retencionId", retencionId.toString());
        cuerpo.put("cuentaBilleteraId", cuentaId.toString());
        cuerpo.put("monto", monto);
        cuerpo.put("motivo", motivo);
        referenciaTipo.ifPresent(t -> cuerpo.put("referenciaTipo", t));
        referenciaId.ifPresent(i -> cuerpo.put("referenciaId", i.toString()));
        cuerpo.put("cerradaEn", cuando.toString());
        return cuerpo;
    }

    /** Una {@code retencion_liberada} por cada retencion que vencio, en la transaccion del UPDATE. */
    static void emitirLiberadas(
            Outbox outbox, DSLContext dsl, List<Liberada> liberadas, OffsetDateTime ahora, UUID correlacion) {
        for (var r : liberadas) {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.retencion_liberada",
                            "retencion_saldo",
                            r.id(),
                            de(
                                    r.id(),
                                    r.cuentaId(),
                                    r.monto().toPlainString(),
                                    r.motivo(),
                                    r.referenciaTipo(),
                                    r.referenciaId(),
                                    ahora),
                            correlacion));
        }
    }
}
