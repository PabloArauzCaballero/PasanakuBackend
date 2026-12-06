package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * MKT Ola 2 · L2 (decision B de Pablo, regla 91.1.5): lo que hace falta del LIBRO de billetera para asentar en el mayor
 * lo que le paso al socio, y el estado del asiento de esa transaccion. Solo lecturas, con el rol de sistema: el
 * consumidor contable no es una persona. Devuelve identificadores, importes y codigos del plan, nunca datos de personas.
 */
@Component
public class LibroDelSocioParaElMayorRepositorio {

    private static final String ESQUEMA = "nucleo_financiero";
    public static final String ORIGEN_ASIENTO = "BILLETERA";

    /** Una pata de la transaccion con la cuenta del plan que su billetera declara (nula si no declara ninguna). */
    public record Pata(
            String tipoDeCuenta, String cuentaContableCodigo, String sentido, BigDecimal monto, String moneda) {
        public boolean esDebito() {
            return "DEBITO".equals(sentido);
        }
    }

    /** El asiento del mayor de esa transaccion y, si ya se corrigio, su contra-asiento. */
    public record AsientoDeLaTransaccion(UUID asientoId, Optional<UUID> contraAsientoId) {}

    public List<Pata> patasDe(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(dsl, () -> dsl.select(
                        DSL.field("c.tipo", String.class),
                        DSL.field("cc.codigo", String.class),
                        DSL.field("m.sentido", String.class),
                        DSL.field("m.monto", BigDecimal.class),
                        DSL.field("c.moneda", String.class))
                .from(DSL.table(DSL.name(ESQUEMA, "movimiento_billetera")).as("m"))
                .join(DSL.table(DSL.name(ESQUEMA, "cuenta_billetera")).as("c"))
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("m.cuenta_billetera_id", UUID.class)))
                .leftJoin(DSL.table(DSL.name(ESQUEMA, "cuenta_contable")).as("cc"))
                .on(DSL.field("cc.id", UUID.class).eq(DSL.field("c.cuenta_contable_id", UUID.class)))
                .where(DSL.field("m.transaccion_id", UUID.class).eq(transaccionId))
                .orderBy(DSL.field("m.orden"))
                .fetch(r -> new Pata(r.value1(), r.value2(), r.value3(), r.value4(), r.value5())));
    }

    /** El asiento CONFIRMADO de la transaccion (origen BILLETERA) y su contra-asiento, si lo tiene. */
    public Optional<AsientoDeLaTransaccion> asientoDe(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(dsl, () -> dsl.select(
                        DSL.field("a.id", UUID.class),
                        DSL.field(
                                "(SELECT r.id FROM nucleo_financiero.asiento_contable r"
                                        + " WHERE r.asiento_reversa_id = a.id LIMIT 1)",
                                UUID.class))
                .from(DSL.table(DSL.name(ESQUEMA, "asiento_contable")).as("a"))
                .where(DSL.field("a.origen_tipo", String.class).eq(ORIGEN_ASIENTO))
                .and(DSL.field("a.origen_id", UUID.class).eq(transaccionId))
                .and(DSL.field("a.estado", String.class).eq("CONFIRMADO"))
                .orderBy(DSL.field("a.numero").desc())
                .limit(1)
                .fetchOptional(r -> new AsientoDeLaTransaccion(r.value1(), Optional.ofNullable(r.value2()))));
    }
}
