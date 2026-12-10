package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * La bandeja de recargas para operacion sobre {@code orden_recarga}: solo lectura.
 *
 * <p>Cursor por {@code (solicitada_en, id)} descendente: el desempate por id hace estable el orden aunque dos ordenes
 * compartan el instante, y una orden nueva entre dos paginas no corre a las demas (con OFFSET si). El filtro de estado
 * es un valor ya validado contra una lista cerrada por quien llama; aca se compara como parametro, nunca se interpola.
 */
@Component
public class BandejaDeRecargasRepositorio {

    private static final org.jooq.Table<?> ORDEN = DSL.table(DSL.name("nucleo_financiero", "orden_recarga"));
    private static final org.jooq.Field<UUID> ID = DSL.field("id", UUID.class);
    private static final org.jooq.Field<OffsetDateTime> SOLICITADA = DSL.field("solicitada_en", OffsetDateTime.class);

    public List<Fila> listar(
            DSLContext dsl,
            Optional<String> estado,
            Optional<OffsetDateTime> despuesDeFecha,
            Optional<UUID> despuesDeId,
            int limite) {
        org.jooq.Condition condicion = DSL.trueCondition();
        if (estado.isPresent()) {
            condicion = condicion.and(DSL.field("estado", String.class).eq(estado.get()));
        }
        if (despuesDeFecha.isPresent() && despuesDeId.isPresent()) {
            condicion = condicion.and(DSL.row(SOLICITADA, ID).lt(despuesDeFecha.get(), despuesDeId.get()));
        }
        return dsl.select(columnas())
                .from(ORDEN)
                .where(condicion)
                .orderBy(SOLICITADA.desc(), ID.desc())
                .limit(limite)
                .fetch(BandejaDeRecargasRepositorio::fila);
    }

    /** La ficha de una orden, con el asiento del mayor de su transaccion (si se acredito) y la persona titular. */
    public Optional<Ficha> ficha(DSLContext dsl, UUID ordenId) {
        return dsl.select(columnas())
                .select(
                        DSL.field(
                                        "(SELECT t.asiento_contable_id FROM nucleo_financiero.transaccion_billetera t"
                                                + " WHERE t.id = orden_recarga.transaccion_id)",
                                        UUID.class)
                                .as("asiento_id"),
                        DSL.field(
                                        "(SELECT c.usuario_id FROM nucleo_financiero.cuenta_billetera c"
                                                + " WHERE c.id = orden_recarga.cuenta_billetera_id)",
                                        UUID.class)
                                .as("titular_id"))
                .from(ORDEN)
                .where(ID.eq(ordenId))
                .fetchOptional(r -> new Ficha(
                        fila(r),
                        Optional.ofNullable(r.get("asiento_id", UUID.class)),
                        r.get("titular_id", UUID.class)));
    }

    /**
     * Las lineas del asiento del mayor, en orden estable (debe primero). Solo lectura sobre
     * `movimiento_contable` (append-only): la bandeja muestra lo que el mayor dice, no lo recalcula.
     */
    public List<LineaDeAsiento> lineasDelAsiento(DSLContext dsl, UUID asientoId) {
        var m = DSL.table(DSL.name("nucleo_financiero", "movimiento_contable")).as("m");
        var c = DSL.table(DSL.name("nucleo_financiero", "cuenta_contable")).as("c");
        return dsl.select(
                        DSL.field("c.codigo", String.class),
                        DSL.field("m.debe", BigDecimal.class),
                        DSL.field("m.haber", BigDecimal.class),
                        DSL.field("m.moneda", String.class))
                .from(m)
                .join(c)
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("m.cuenta_id", UUID.class)))
                .where(DSL.field("m.asiento_id", UUID.class).eq(asientoId))
                .orderBy(DSL.field("m.debe").desc(), DSL.field("c.codigo"), DSL.field("m.id"))
                .fetch(r -> new LineaDeAsiento(
                        r.value1(), r.value2(), r.value3(), r.value4().strip()));
    }

    public List<Discrepancia> discrepanciasDe(DSLContext dsl, UUID ordenId) {
        return dsl.select(DSL.field("tipo", String.class), DSL.field("detectada_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "discrepancia_proveedor")))
                .where(DSL.field("referencia_tipo", String.class).eq("ORDEN_RECARGA"))
                .and(DSL.field("referencia_id", UUID.class).eq(ordenId))
                .orderBy(DSL.field("detectada_en").desc(), DSL.field("id").desc())
                .fetch(r -> new Discrepancia(r.value1(), r.value2()));
    }

    /** Quien leyo el historial de recargas de quien, cuando, desde donde y para que. Nunca el dato en si. */
    public void registrarLectura(
            DSLContext dsl, UUID consultor, UUID afectado, UUID ordenId, String ip, OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultor)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), afectado)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), "HISTORIAL_PAGOS")
                .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                .set(
                        DSL.field(DSL.name("justificacion"), String.class),
                        "Ficha de la recarga " + ordenId + " en la bandeja de operacion (CU-10)")
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }

    private static org.jooq.SelectField<?>[] columnas() {
        return new org.jooq.SelectField<?>[] {
            ID,
            DSL.field("cuenta_billetera_id", UUID.class),
            DSL.field("estado", String.class),
            DSL.field("medio", String.class),
            DSL.field("monto_bruto", BigDecimal.class),
            DSL.field("monto_acreditado", BigDecimal.class),
            DSL.field("moneda", String.class),
            SOLICITADA,
            DSL.field("expira_en", OffsetDateTime.class),
            DSL.field("acreditada_en", OffsetDateTime.class)
        };
    }

    private static Fila fila(Record r) {
        Moneda moneda = Moneda.valueOf(r.get("moneda", String.class).trim());
        return new Fila(
                r.get(ID),
                r.get("cuenta_billetera_id", UUID.class),
                r.get("estado", String.class),
                r.get("medio", String.class),
                Dinero.de(r.get("monto_bruto", BigDecimal.class), moneda),
                Dinero.de(r.get("monto_acreditado", BigDecimal.class), moneda),
                r.get(SOLICITADA),
                r.get("expira_en", OffsetDateTime.class),
                Optional.ofNullable(r.get("acreditada_en", OffsetDateTime.class)));
    }

    /** Una fila: identificadores, estado e importes con moneda; nada de la persona. */
    public record Fila(
            UUID id,
            UUID cuentaId,
            String estado,
            String medio,
            Dinero bruto,
            Dinero acreditara,
            OffsetDateTime solicitadaEn,
            OffsetDateTime expiraEn,
            Optional<OffsetDateTime> acreditadaEn) {}

    /** Los titulares (personas) de las cuentas listadas, sin repetir: a quien se le deja el rastro de la bandeja. */
    public List<UUID> titularesDe(DSLContext dsl, java.util.Collection<UUID> cuentas) {
        if (cuentas.isEmpty()) {
            return List.of();
        }
        return dsl.selectDistinct(DSL.field(DSL.name("usuario_id"), UUID.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                .where(DSL.field(DSL.name("id"), UUID.class).in(cuentas))
                .and(DSL.field(DSL.name("usuario_id"), UUID.class).isNotNull())
                .fetch(0, UUID.class);
    }

    public record Ficha(Fila fila, Optional<UUID> asientoId, UUID titularId) {}

    public record Discrepancia(String tipo, OffsetDateTime detectadaEn) {}

    public record LineaDeAsiento(String cuenta, BigDecimal debe, BigDecimal haber, String moneda) {}
}
