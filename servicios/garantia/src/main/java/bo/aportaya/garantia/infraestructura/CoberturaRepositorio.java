package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * F3.S3.M2/M3 · {@code cobertura_incumplimiento}, {@code deuda_participante} (la del fondo) y {@code subrogacion}.
 *
 * <p>La base sostiene lo importante: una cobertura por obligacion ({@code uq_cobertura_incumplimiento_obligacion_id}) y
 * una por expediente. Aca no se confia en un {@code SELECT} previo: el INSERT usa {@code ON CONFLICT DO NOTHING}.
 */
@Component
public class CoberturaRepositorio {

    public static final String SIN_SALDO = "FONDO_SIN_SALDO";

    public record Cobertura(UUID id, String estado, String motivoRechazo) {}

    public Optional<Cobertura> deLaObligacion(DSLContext dsl, UUID obligacionId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("estado", String.class),
                        DSL.field("motivo_rechazo", String.class))
                .from(DSL.table(DSL.name("garantia", "cobertura_incumplimiento")))
                .where(DSL.field("obligacion_id", UUID.class).eq(obligacionId))
                .fetchOptional(r -> new Cobertura(r.value1(), r.value2(), r.value3()));
    }

    /** Inserta la cobertura; vacio si la obligacion ya tenia una (el duplicado no escribe nada). */
    public Optional<UUID> insertar(
            DSLContext dsl,
            UUID fondoId,
            UUID registroId,
            UUID obligacionId,
            UUID periodoId,
            Dinero solicitado,
            Dinero cubierto,
            String estado,
            String motivoRechazo,
            OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        var obligacion = DSL.field("obligacion_id", UUID.class);
        boolean aplicada = "APLICADA".equals(estado);
        return dsl.insertInto(DSL.table(DSL.name("garantia", "cobertura_incumplimiento")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("fondo_id", UUID.class), fondoId)
                .set(DSL.field("registro_id", UUID.class), registroId)
                .set(obligacion, obligacionId)
                .set(DSL.field("periodo_id", UUID.class), periodoId)
                .set(DSL.field("monto_solicitado", BigDecimal.class), solicitado.monto())
                .set(DSL.field("monto_cubierto", BigDecimal.class), cubierto.monto())
                .set(
                        DSL.field("porcentaje_cobertura", BigDecimal.class),
                        aplicada ? BigDecimal.ONE.scaleByPowerOfTen(2) : BigDecimal.ZERO)
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("requirio_aprobacion_manual", Boolean.class), false)
                .set(DSL.field("motivo_rechazo", String.class), motivoRechazo)
                .set(DSL.field("solicitada_en", OffsetDateTime.class), ahora)
                .set(DSL.field("aplicada_en", OffsetDateTime.class), aplicada ? ahora : null)
                .onConflict(obligacion)
                .doNothing()
                .returningResult(DSL.field("id", UUID.class))
                .fetchOptional(r -> r.value1());
    }

    /**
     * Una cobertura RECHAZADA por falta de saldo se reintenta: pasa a APLICADA cuando el fondo ya alcanza, a nombre del
     * expediente por el que se cubre ahora.
     */
    public boolean aplicarLaRechazadaPorSaldo(
            DSLContext dsl, UUID coberturaId, UUID registroId, Dinero cubierto, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("garantia", "cobertura_incumplimiento")))
                        .set(DSL.field("estado", String.class), "APLICADA")
                        .set(DSL.field("registro_id", UUID.class), registroId)
                        .set(DSL.field("monto_cubierto", BigDecimal.class), cubierto.monto())
                        .set(DSL.field("porcentaje_cobertura", BigDecimal.class), BigDecimal.ONE.scaleByPowerOfTen(2))
                        .set(DSL.field("motivo_rechazo", String.class), (String) null)
                        .set(DSL.field("aplicada_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class).eq(coberturaId))
                        .and(DSL.field("estado", String.class).eq("RECHAZADA"))
                        .and(DSL.field("motivo_rechazo", String.class).eq(SIN_SALDO))
                        .execute()
                == 1;
    }

    /** M3 · la deuda del moroso con el fondo: nace con el monto cubierto, subrogada. */
    public UUID crearDeudaSubrogada(
            DSLContext dsl,
            UUID usuarioId,
            UUID participanteId,
            UUID grupoId,
            UUID registroId,
            UUID coberturaId,
            Dinero monto,
            LocalDate exigibleDesde,
            LocalDate prescribeEl) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("garantia", "deuda_participante")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("participante_id", UUID.class), participanteId)
                .set(DSL.field("grupo_id", UUID.class), grupoId)
                .set(DSL.field("registro_id", UUID.class), registroId)
                .set(DSL.field("cobertura_id", UUID.class), coberturaId)
                .set(DSL.field("acreedor", String.class), "FONDO_GARANTIA")
                .set(DSL.field("capital_original", BigDecimal.class), monto.monto())
                .set(DSL.field("recargos_acumulados", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("total_abonado", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("saldo_actual", BigDecimal.class), monto.monto())
                .set(DSL.field("moneda", String.class), monto.moneda().name())
                .set(DSL.field("estado", String.class), "VIGENTE")
                .set(DSL.field("es_subrogada", Boolean.class), true)
                .set(DSL.field("fecha_exigibilidad", LocalDate.class), exigibleDesde)
                .set(DSL.field("fecha_prescripcion", LocalDate.class), prescribeEl)
                .set(DSL.field("dias_vencida", Short.class), (short) 0)
                .set(DSL.field("version", Integer.class), 0)
                .execute();
        return id;
    }

    public UUID registrarSubrogacion(
            DSLContext dsl, UUID coberturaId, UUID deudaId, Dinero monto, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("garantia", "subrogacion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("cobertura_id", UUID.class), coberturaId)
                .set(DSL.field("deuda_id", UUID.class), deudaId)
                .set(DSL.field("acreedor_original", String.class), "GRUPO")
                .set(DSL.field("acreedor_subrogado", String.class), "FONDO_GARANTIA")
                .set(DSL.field("monto_subrogado", BigDecimal.class), monto.monto())
                .set(DSL.field("fecha", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }
}
