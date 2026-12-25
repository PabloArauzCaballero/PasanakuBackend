package bo.aportaya.aportes.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** CU-19 · la aprobacion de un reembolso en su historial (R-BIL-30), y los aprobados cuya plata todavia no volvio. */
public class AprobacionDeReembolsoRepositorio {

    /**
     * Aprueba. El estado {@code SOLICITADO} exigido en la escritura decide la carrera: dos aprobaciones simultaneas no
     * devuelven la plata dos veces. R8-23: y el pago tiene que seguir vigente ({@code ACREDITADO}/{@code CONCILIADO}); sobre un
     * pago {@code REVERSADO} ni con reversa no aplicada (R8-27), nada.
     *
     * @param estado {@code EJECUTADO} si la plata vuelve sola a la billetera; {@code APROBADO} si alguien la tiene que devolver
     */
    public boolean aprobar(
            DSLContext dsl, UUID reembolsoId, String estado, UUID aprobadoPor, OffsetDateTime ahora) {
        // F1.L1.M08 · R-BIL-30: el reembolso es append-only; quien aprueba y cuando quedan en su historial.
        return dsl.execute(
                        """
                        INSERT INTO aportes.historial_estado_reembolso
                            (id, reembolso_id, estado_anterior, estado_nuevo, ejecutado_por, fecha_hora)
                        SELECT gen_random_uuid(), r.id, 'SOLICITADO', ?, ?, ?::timestamptz
                          FROM aportes.reembolso r
                          JOIN aportes.pago ON pago.id = r.pago_id
                         WHERE r.id = ?
                           AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                          WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                        r.estado) = 'SOLICITADO'
                           AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                                          WHERE h.pago_id = pago.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                        pago.estado) IN ('ACREDITADO', 'CONCILIADO')
                           AND NOT EXISTS (SELECT 1 FROM aportes.evento_consumido m WHERE m.id_evento = pago.id AND m.consumidor IN (?, ?))
                        ON CONFLICT (reembolso_id, estado_anterior) DO NOTHING
                        """,
                        estado,
                        aprobadoPor,
                        ahora,
                        reembolsoId,
                        ReversaDePagoRepositorio.MARCA_PAGO_NO_APLICADO,
                        CierreDeAportesRepositorio.MARCA_PAGO_CERRADO)
                == 1;
    }

    /** Quien aprobo el reembolso y como quedo, segun su historial (R-BIL-30); vacio si sigue solicitado. */
    public Optional<Aprobacion> aprobacionDe(DSLContext dsl, UUID reembolsoId) {
        return dsl.select(DSL.field("ejecutado_por", UUID.class), DSL.field("estado_nuevo", String.class))
                .from(DSL.table(DSL.name("aportes", "historial_estado_reembolso")))
                .where(DSL.field("reembolso_id", UUID.class).eq(reembolsoId))
                .and(DSL.field("estado_anterior", String.class).eq("SOLICITADO"))
                .and(DSL.field("estado_nuevo", String.class).in("EJECUTADO", "APROBADO"))
                .fetchOptional(r -> new Aprobacion(r.value1(), r.value2()));
    }

    public String canalDelPago(DSLContext dsl, UUID pagoId) {
        return dsl.select(DSL.field("canal", String.class))
                .from(DSL.table(DSL.name("aportes", "pago")))
                .where(DSL.field("id", UUID.class).eq(pagoId))
                .fetchOne(DSL.field("canal", String.class));
    }

    /** Los aprobados que nadie devolvio todavia, el mas viejo primero. */
    public List<PorDevolver> porDevolver(DSLContext dsl, Optional<Desde> desde, int limite) {
        return dsl.fetch(
                        """
                        SELECT r.id, r.pago_id, p.canal, r.monto, COALESCE(r.moneda, p.moneda) AS moneda, r.motivo, h.fecha_hora
                          FROM aportes.historial_estado_reembolso h
                          JOIN aportes.reembolso r ON r.id = h.reembolso_id
                          JOIN aportes.pago p ON p.id = r.pago_id
                         WHERE h.estado_nuevo = 'APROBADO'
                           AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_reembolso s
                                            WHERE s.reembolso_id = h.reembolso_id AND s.estado_anterior = 'APROBADO')
                           AND (CAST(? AS timestamptz) IS NULL
                                OR (h.fecha_hora, r.id) > (CAST(? AS timestamptz), CAST(? AS uuid)))
                         ORDER BY h.fecha_hora, r.id LIMIT ?
                        """,
                        desde.map(Desde::aprobadoEn).orElse(null),
                        desde.map(Desde::aprobadoEn).orElse(null),
                        desde.map(Desde::reembolsoId).orElse(null),
                        limite)
                .map(f -> new PorDevolver(
                        f.get("id", UUID.class),
                        f.get("pago_id", UUID.class),
                        f.get("canal", String.class),
                        f.get("monto", BigDecimal.class),
                        f.get("moneda", String.class).trim(),
                        f.get("motivo", String.class),
                        f.get("fecha_hora", OffsetDateTime.class)));
    }

    public record Aprobacion(UUID quien, String estado) {}

    /** Desde donde seguir la lista. */
    public record Desde(OffsetDateTime aprobadoEn, UUID reembolsoId) {}

    public record PorDevolver(
            UUID reembolsoId,
            UUID pagoId,
            String canal,
            BigDecimal monto,
            String moneda,
            String motivo,
            OffsetDateTime aprobadoEn) {}
}
