package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.ConsumoDeLimites;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Lee {@code catalogo.limite_operativo_billetera}: los topes que desbloquea un nivel.
 *
 * <p>Solo lectura y solo del catalogo. El consumo acumulado y el nivel de la cuenta son de
 * {@code nucleo-financiero} y se le preguntan por contrato ({@link ConsumoDeLimites}): este servicio no lee
 * esquemas ajenos (invariante 11, regla 98.1.1, H4.S5.M2).
 */
@Component
public class LimiteRepositorio {

    /** Los topes vigentes de un nivel, para poder decir que desbloquea subir. */
    public List<Tope> vigentesPara(DSLContext dsl, String nivelDiligencia, LocalDate hoy) {
        return dsl.select(
                        DSL.field("concepto", String.class),
                        DSL.field("ventana", String.class),
                        DSL.field("monto_maximo", BigDecimal.class),
                        DSL.field("cantidad_maxima", Integer.class),
                        DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("catalogo", "limite_operativo_billetera")))
                .where(DSL.field("nivel_debida_diligencia").eq(nivelDiligencia))
                .and(DSL.field("activo", Boolean.class).isTrue())
                .and(DSL.field("vigente_desde", LocalDate.class).le(hoy))
                .and(DSL.field("vigente_hasta")
                        .isNull()
                        .or(DSL.field("vigente_hasta", LocalDate.class).ge(hoy)))
                .orderBy(DSL.field("concepto"), DSL.field("ventana"))
                .fetch(fila -> new Tope(
                        fila.get("concepto", String.class),
                        fila.get("ventana", String.class),
                        fila.get("monto_maximo", BigDecimal.class),
                        fila.get("cantidad_maxima", Integer.class),
                        fila.get("moneda", String.class)));
    }

    /**
     * Los topes de un concepto y nivel, con lo ya consumido en la ventana vigente.
     *
     * <p>El consumo NO se lee aca: es de {@code nucleo-financiero}, que lo entrega por su contrato
     * ({@link ConsumoDeLimites}, H4.S5.M2, regla 98.1.1). Esta consulta lee solo el catalogo y empareja cada tope con
     * lo consumido de ese limite, igual que el {@code LEFT JOIN} que antes cruzaba la base ajena: un limite sin
     * consumo vigente cuenta cero, y cada fila de consumo vigente da su propia fila.
     *
     * <p>Evaluar no reserva: el acumulado que vale para mover plata lo bloquea el CU-40 de {@code nucleo-financiero}
     * dentro de la transaccion de la operacion.
     */
    public List<TopeConConsumo> conConsumo(
            DSLContext dsl,
            String nivelDiligencia,
            String concepto,
            LocalDate hoy,
            List<ConsumoDeLimites.Consumo> consumos) {
        var topes = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("concepto", String.class),
                        DSL.field("ventana", String.class),
                        DSL.field("monto_maximo", BigDecimal.class),
                        DSL.field("cantidad_maxima", Integer.class),
                        DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("catalogo", "limite_operativo_billetera")))
                .where(DSL.field("nivel_debida_diligencia", String.class)
                        .eq(nivelDiligencia)
                        .and(DSL.field("concepto", String.class).eq(concepto))
                        .and(DSL.field("activo", Boolean.class).isTrue())
                        .and(DSL.field("vigente_desde", LocalDate.class).le(hoy))
                        .and(DSL.field("vigente_hasta", LocalDate.class)
                                .isNull()
                                .or(DSL.field("vigente_hasta", LocalDate.class).ge(hoy))))
                .orderBy(DSL.field("ventana"))
                .fetch();
        List<TopeConConsumo> resultado = new ArrayList<>();
        for (var t : topes) {
            UUID limiteId = t.get("id", UUID.class);
            var propios = consumos.stream()
                    .filter(c -> c.limiteId().equals(limiteId))
                    .toList();
            if (propios.isEmpty()) {
                resultado.add(fila(t, BigDecimal.ZERO, 0, null));
            }
            for (var c : propios) {
                resultado.add(fila(t, c.montoAcumulado(), c.cantidadAcumulada(), c.moneda()));
            }
        }
        return resultado;
    }

    private static TopeConConsumo fila(
            org.jooq.Record t, BigDecimal consumido, int cantidad, String monedaDelConsumo) {
        return new TopeConConsumo(
                t.get("concepto", String.class),
                t.get("ventana", String.class),
                t.get("monto_maximo", BigDecimal.class),
                t.get("cantidad_maxima", Integer.class),
                t.get("moneda", String.class),
                consumido,
                cantidad,
                monedaDelConsumo);
    }

    public record Tope(
            String concepto, String ventana, BigDecimal montoMaximo, Integer cantidadMaxima, String moneda) {}

    public record TopeConConsumo(
            String concepto,
            String ventana,
            BigDecimal montoMaximo,
            Integer cantidadMaxima,
            String moneda,
            BigDecimal consumido,
            int cantidadConsumida,
            String monedaDelConsumo) {

        /** Un consumo en otra moneda que el tope no se compara: sumar BOB con USD no es un limite (regla 91.1.2). */
        public boolean monedasCoinciden() {
            return monedaDelConsumo == null || monedaDelConsumo.equals(moneda);
        }
    }
}
