package bo.aportaya.nucleofinanciero.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-13 5a · las retenciones que pasaron su fecha. Corre como sistema: son de cualquier persona. */
@Component
public class RetencionesVencidasRepositorio {

    /** Ni la de un retiro (la cierra su orden, R-BIL-38) ni una cuya entrega ya se confirmo (solo se paga). */
    private static final String VENCIDA =
            """
            r.estado = 'VIGENTE' AND r.expira_en < CAST(? AS timestamptz) AND NOT r.ejecucion_pendiente
              AND r.referencia_tipo IS DISTINCT FROM 'ORDEN_RETIRO'""";

    /** Se suelta sola: por su motivo, y si la billetera no esta congelada ni bloqueada. */
    private static final String SOLA =
            "r.motivo = ANY(?::text[]) AND c.estado NOT IN ('CONGELADA', 'BLOQUEADA_AUTORIDAD')";

    private static final String DESDE =
            " FROM nucleo_financiero.retencion_saldo r JOIN nucleo_financiero.cuenta_billetera c ON c.id = r.cuenta_billetera_id WHERE ";

    public List<Vencida> siguientes(
            DSLContext dsl, OffsetDateTime ahora, List<String> motivos, Optional<Vencida> despuesDe, int limite) {
        return dsl.fetch(
                        "SELECT r.id, r.cuenta_billetera_id, r.expira_en" + DESDE + VENCIDA + " AND " + SOLA
                                + " AND (CAST(? AS timestamptz) IS NULL OR (r.expira_en, r.id) > (CAST(? AS timestamptz), CAST(? AS uuid)))"
                                + " ORDER BY r.expira_en, r.id LIMIT ?",
                        ahora,
                        motivos.toArray(String[]::new),
                        despuesDe.map(Vencida::expiraEn).orElse(null),
                        despuesDe.map(Vencida::expiraEn).orElse(null),
                        despuesDe.map(Vencida::id).orElse(null),
                        limite)
                .map(f -> new Vencida(
                        f.get("id", UUID.class),
                        f.get("cuenta_billetera_id", UUID.class),
                        f.get("expira_en", OffsetDateTime.class)));
    }

    /** La toma si sigue en condiciones. Con la billetera ya tomada: es el orden del pago, y asi no se traban entre si. */
    public boolean tomar(DSLContext dsl, UUID id, OffsetDateTime ahora, List<String> motivos) {
        return dsl.fetchOptional(
                        "SELECT r.id" + DESDE + "r.id = ? AND " + VENCIDA + " AND " + SOLA + " FOR UPDATE OF r",
                        id,
                        ahora,
                        motivos.toArray(String[]::new))
                .isPresent();
    }

    /** @param antesDe con un margen: la que vencio recien no es un problema. */
    public Atrasadas contar(DSLContext dsl, OffsetDateTime antesDe, List<String> motivos) {
        var f = dsl.fetchSingle(
                "SELECT count(*) FILTER (WHERE " + SOLA + ") AS solas, count(*) AS todas" + DESDE + VENCIDA,
                motivos.toArray(String[]::new),
                antesDe);
        long solas = f.get("solas", Long.class);
        return new Atrasadas(solas, f.get("todas", Long.class) - solas);
    }

    public record Vencida(UUID id, UUID cuentaId, OffsetDateTime expiraEn) {}

    /**
     * @param sinLiberar ya debian haber vuelto solas
     * @param porMirar vencidas que espera una persona: por su motivo o por el estado de la billetera
     */
    public record Atrasadas(long sinLiberar, long porMirar) {}
}
