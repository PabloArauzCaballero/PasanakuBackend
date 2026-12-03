package bo.aportaya.nucleofinanciero.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * El consumo de los limites de una billetera en sus ventanas vigentes, para que {@code cumplimiento} lo pregunte por
 * contrato en vez de leer esta base (H4.S5.M2, regla 98.1.1).
 *
 * <p>Solo lectura y SIN bloqueo: quien decide sobre plata es el CU-40 de este servicio, que lee el acumulado con
 * {@code FOR UPDATE} dentro de la transaccion de la operacion ({@code LimiteRepositorio#acumuladoBloqueado}). Esta
 * consulta responde lo mismo que la lectura que {@code cumplimiento} hacia antes con un {@code JOIN}: las filas cuya
 * ventana contiene el instante pedido.
 */
@Component
public class ConsumoDeLimitesRepositorio {

    private static final String ESQUEMA = "nucleo_financiero";

    /** Las filas de consumo de la cuenta cuya ventana contiene {@code instante}, ordenadas por limite. */
    public List<Consumo> vigentes(DSLContext dsl, UUID cuentaId, OffsetDateTime instante) {
        return dsl.select(
                        DSL.field("limite_id", UUID.class),
                        DSL.field("ventana_inicio", OffsetDateTime.class),
                        DSL.field("ventana_fin", OffsetDateTime.class),
                        DSL.field("monto_acumulado", BigDecimal.class),
                        DSL.field("cantidad_acumulada", Integer.class))
                .from(DSL.table(DSL.name(ESQUEMA, "consumo_limite")))
                .where(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                .and(DSL.val(instante)
                        .between(
                                DSL.field("ventana_inicio", OffsetDateTime.class),
                                DSL.field("ventana_fin", OffsetDateTime.class)))
                .orderBy(DSL.field("limite_id"), DSL.field("ventana_inicio"))
                .fetch(f -> new Consumo(
                        f.get("limite_id", UUID.class),
                        f.get("ventana_inicio", OffsetDateTime.class),
                        f.get("ventana_fin", OffsetDateTime.class),
                        f.get("monto_acumulado", BigDecimal.class),
                        f.get("cantidad_acumulada", Integer.class)));
    }

    public record Consumo(
            UUID limiteId,
            OffsetDateTime ventanaInicio,
            OffsetDateTime ventanaFin,
            BigDecimal montoAcumulado,
            int cantidadAcumulada) {}
}
