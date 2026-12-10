package bo.aportaya.aportes.infraestructura;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M4 · la preferencia de pago automatico de una participacion (tabla {@code aportes.pago_automatico}) y la lectura de
 * las cuotas que el trabajo diario debe pagar. Es una preferencia de quien paga: se escribe con el contexto de sistema
 * DESPUES de que el caso de uso verifico que el participante es de la sesion (la tabla niega por omision al titular).
 */
@Component
public class PagoAutomaticoRepositorio {

    private static final String ESQUEMA = "aportes";

    public record Preferencia(UUID participanteId, UUID usuarioId, boolean activo) {}

    /** Una cuota que el pago automatico debe cobrar hoy: vencida y todavia dentro de la gracia. */
    public record CuotaPorPagar(UUID obligacionId, UUID participanteId, UUID usuarioId) {}

    public Optional<Preferencia> ver(DSLContext dsl, UUID participanteId) {
        return dsl.select(
                        DSL.field("participante_id", UUID.class),
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("activo", Boolean.class))
                .from(DSL.table(DSL.name(ESQUEMA, "pago_automatico")))
                .where(DSL.field("participante_id", UUID.class).eq(participanteId))
                .fetchOptional(f -> new Preferencia(
                        f.get("participante_id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("activo", Boolean.class)));
    }

    /**
     * Activa o desactiva. Una sola fila por participante (unica): el segundo pedido actualiza la misma. {@code activado_en}
     * se fija al pasar a activo y se conserva al desactivar.
     */
    public void guardar(DSLContext dsl, UUID participanteId, UUID usuarioId, boolean activo, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO aportes.pago_automatico (id, participante_id, usuario_id, activo, activado_en, actualizado_en)
                VALUES (?, ?, ?, ?, CAST(? AS timestamptz), CAST(? AS timestamptz))
                ON CONFLICT (participante_id) DO UPDATE
                   SET usuario_id = EXCLUDED.usuario_id,
                       activo = EXCLUDED.activo,
                       activado_en = CASE WHEN EXCLUDED.activo AND NOT aportes.pago_automatico.activo
                                          THEN EXCLUDED.activado_en ELSE aportes.pago_automatico.activado_en END,
                       actualizado_en = EXCLUDED.actualizado_en
                """,
                UUID.randomUUID(),
                participanteId,
                usuarioId,
                activo,
                activo ? ahora : null,
                ahora);
    }

    /**
     * Las cuotas periodicas con pendiente de las participaciones con pago automatico ACTIVO, que vencieron ({@code
     * fecha_vencimiento <= hoy}) y siguen dentro de la gracia ({@code hoy <= fecha_fin_gracia}): pasada la gracia ya no se
     * cobra sola, porque el periodo puede haber cerrado y eso lo decide la mora, no un trabajo. Orden estable.
     */
    public List<CuotaPorPagar> cuotasDeHoy(DSLContext dsl, LocalDate hoy) {
        return dsl.select(
                        DSL.field("o.id", UUID.class).as("obligacion_id"),
                        DSL.field("o.participante_id", UUID.class).as("participante_id"),
                        DSL.field("p.usuario_id", UUID.class).as("usuario_id"))
                .from(DSL.table(DSL.name(ESQUEMA, "obligacion_aporte")).as("o"))
                .join(DSL.table(DSL.name(ESQUEMA, "pago_automatico")).as("p"))
                .on(DSL.field("p.participante_id", UUID.class).eq(DSL.field("o.participante_id", UUID.class)))
                .where(DSL.field("p.activo", Boolean.class).isTrue())
                .and(DSL.field("o.tipo", String.class).eq("APORTE_PERIODICO"))
                .and(DSL.field("o.estado", String.class).in("PENDIENTE", "PAGADO_PARCIAL", "VENCIDO", "EN_MORA"))
                .and(DSL.field("o.saldo_pendiente", java.math.BigDecimal.class).gt(java.math.BigDecimal.ZERO))
                .and(DSL.field("o.fecha_vencimiento", LocalDate.class).le(hoy))
                .and(DSL.field("o.fecha_fin_gracia", LocalDate.class).ge(hoy))
                .orderBy(DSL.field("o.fecha_vencimiento"), DSL.field("o.id"))
                .fetch(f -> new CuotaPorPagar(
                        f.get("obligacion_id", UUID.class),
                        f.get("participante_id", UUID.class),
                        f.get("usuario_id", UUID.class)));
    }
}
