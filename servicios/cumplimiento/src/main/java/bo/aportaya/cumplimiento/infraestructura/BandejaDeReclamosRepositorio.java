package bo.aportaya.cumplimiento.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * La bandeja y la ficha de {@code reclamo_cliente}: solo lectura (CU-52, backoffice carril A · H3).
 *
 * <p>El orden es el limite vigente —la prorroga si la hay, si no el plazo de respuesta— y el id
 * desempata: dos reclamos que vencen en el mismo instante no se reordenan entre paginas. Los plazos
 * son los guardados (R-CON-01): aca no se calcula ninguno.
 */
@Component
public class BandejaDeReclamosRepositorio {

    private static final String COLUMNAS =
            """
        SELECT r.id, r.codigo, r.categoria, r.producto, r.canal_ingreso, r.monto_reclamado, r.moneda, r.estado,
               r.fecha_ingreso, r.plazo_respuesta, r.plazo_prorrogado_hasta, r.dias_habiles_plazo,
               COALESCE(r.plazo_prorrogado_hasta, r.plazo_respuesta) AS limite_vigente, r.responsable_id
        """;

    private static final String TEXTO =
            ", r.descripcion, r.resultado, r.respuesta, r.fecha_respuesta, r.devolucion_comision_id"
                    + " FROM cumplimiento.reclamo_cliente r ";

    private static final String SQL_BASE =
            COLUMNAS + " FROM cumplimiento.reclamo_cliente r WHERE r.estado = ANY(?::varchar[])";
    private static final String SQL_CON_CURSOR = SQL_BASE
            + " AND (COALESCE(r.plazo_prorrogado_hasta, r.plazo_respuesta), r.id) > (?::timestamptz, ?::uuid) ORDER BY limite_vigente, r.id LIMIT ?";
    private static final String SQL_SIN_CURSOR = SQL_BASE + " ORDER BY limite_vigente, r.id LIMIT ?";

    public List<EnBandeja> pagina(
            DSLContext dsl,
            List<String> estados,
            Optional<OffsetDateTime> despuesDeLimite,
            Optional<UUID> despuesDeId,
            int limite) {
        String[] estadosArr = estados.toArray(String[]::new);
        if (despuesDeLimite.isPresent() && despuesDeId.isPresent()) {
            return dsl.fetch(SQL_CON_CURSOR, estadosArr, despuesDeLimite.get(), despuesDeId.get(), limite)
                    .map(BandejaDeReclamosRepositorio::enBandeja);
        }
        return dsl.fetch(SQL_SIN_CURSOR, estadosArr, limite).map(BandejaDeReclamosRepositorio::enBandeja);
    }

    /** Los de una persona, el mas nuevo primero. El dueno va en la consulta, ademas de la politica de fila. */
    public List<Ficha> propios(
            DSLContext dsl, UUID usuarioId, Optional<OffsetDateTime> desde, Optional<UUID> desdeId, int limite) {
        String cursor = desde.isPresent() ? " AND (r.fecha_ingreso, r.id) < (?::timestamptz, ?::uuid)" : "";
        Object[] valores = desde.isPresent()
                ? new Object[] {usuarioId, desde.get(), desdeId.orElseThrow(), limite}
                : new Object[] {usuarioId, limite};
        return dsl.fetch(
                        COLUMNAS + TEXTO + "WHERE r.usuario_id = ?" + cursor
                                + " ORDER BY r.fecha_ingreso DESC, r.id DESC LIMIT ?",
                        valores)
                .map(BandejaDeReclamosRepositorio::enFicha);
    }

    public Optional<Ficha> ficha(DSLContext dsl, UUID reclamoId) {
        return Optional.ofNullable(dsl.fetchOne(COLUMNAS + TEXTO + "WHERE r.id = ?", reclamoId))
                .map(BandejaDeReclamosRepositorio::enFicha);
    }

    private static Ficha enFicha(Record f) {
        return new Ficha(
                enBandeja(f),
                f.get("descripcion", String.class),
                f.get("resultado", String.class),
                f.get("respuesta", String.class),
                f.get("fecha_respuesta", OffsetDateTime.class),
                f.get("devolucion_comision_id", UUID.class));
    }

    private static EnBandeja enBandeja(Record f) {
        return new EnBandeja(
                f.get("id", UUID.class),
                f.get("codigo", String.class),
                f.get("categoria", String.class),
                f.get("producto", String.class),
                f.get("canal_ingreso", String.class),
                f.get("monto_reclamado", BigDecimal.class),
                f.get("moneda", String.class),
                f.get("estado", String.class),
                f.get("fecha_ingreso", OffsetDateTime.class),
                f.get("plazo_respuesta", OffsetDateTime.class),
                f.get("plazo_prorrogado_hasta", OffsetDateTime.class),
                f.get("dias_habiles_plazo", Integer.class),
                f.get("limite_vigente", OffsetDateTime.class),
                f.get("responsable_id", UUID.class));
    }

    /** Una fila de la bandeja: sin texto del reclamo ni persona que reclama (respuesta minima). */
    /** Los titulares de estos reclamos, solo para el rastro de lectura (D9): no salen del servicio. */
    public List<UUID> titularesDe(DSLContext dsl, List<UUID> reclamoIds) {
        if (reclamoIds.isEmpty()) {
            return List.of();
        }
        return dsl.fetch(
                        "SELECT DISTINCT usuario_id FROM cumplimiento.reclamo_cliente WHERE id = ANY(?::uuid[])",
                        (Object) reclamoIds.toArray(UUID[]::new))
                .map(f -> f.get("usuario_id", UUID.class));
    }

    public record EnBandeja(
            UUID id,
            String codigo,
            String categoria,
            String producto,
            String canalIngreso,
            BigDecimal montoReclamado,
            String moneda,
            String estado,
            OffsetDateTime fechaIngreso,
            OffsetDateTime plazoRespuesta,
            OffsetDateTime plazoProrrogadoHasta,
            int diasHabilesPlazo,
            OffsetDateTime limiteVigente,
            UUID responsableId) {}

    public record Ficha(
            EnBandeja reclamo,
            String descripcion,
            String resultado,
            String respuesta,
            OffsetDateTime fechaRespuesta,
            UUID devolucionId) {}
}
