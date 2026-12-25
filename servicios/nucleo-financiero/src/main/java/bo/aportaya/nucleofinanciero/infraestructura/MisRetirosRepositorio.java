package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.MiRetiro;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Los retiros de UNA billetera, con la sesion del titular: la politica de fila tambien los filtra. */
@Component
public class MisRetirosRepositorio {

    public Optional<MiRetiro> ver(DSLContext dsl, UUID ordenId) {
        return leer(dsl, DSL.field("o.id", UUID.class).eq(ordenId), 1).stream().findFirst();
    }

    /** De la mas nueva a la mas vieja, con desempate por id (orden determinista, regla 96.6.2). */
    public List<MiRetiro> de(DSLContext dsl, UUID cuentaId, Optional<MiRetiro.Cursor> despuesDe, int limite) {
        var condicion = DSL.field("o.cuenta_billetera_id", UUID.class).eq(cuentaId);
        if (despuesDe.isPresent()) {
            condicion = condicion.and(
                    DSL.row(DSL.field("o.solicitada_en", OffsetDateTime.class), DSL.field("o.id", UUID.class))
                            .lt(DSL.row(
                                    DSL.val(despuesDe.get().solicitadoEn()),
                                    DSL.val(despuesDe.get().ordenId()))));
        }
        return leer(dsl, condicion, limite);
    }

    private static List<MiRetiro> leer(DSLContext dsl, Condition condicion, int limite) {
        return dsl.select(
                        DSL.field("o.id", UUID.class).as("id"),
                        DSL.field("o.estado", String.class).as("estado"),
                        DSL.field("o.monto_solicitado", BigDecimal.class).as("solicitado"),
                        DSL.field("o.costo_retiro", BigDecimal.class).as("costo"),
                        DSL.field("o.monto_neto", BigDecimal.class).as("neto"),
                        DSL.field("o.moneda", String.class).as("moneda"),
                        DSL.field("o.solicitada_en", OffsetDateTime.class).as("solicitada"),
                        DSL.field("o.pagada_en", OffsetDateTime.class).as("resuelta"),
                        DSL.field("i.entidad_financiera", String.class).as("entidad"),
                        DSL.field("i.enmascarado", String.class).as("enmascarado"))
                .from(DSL.table(DSL.name("nucleo_financiero", "orden_retiro")).as("o"))
                .join(DSL.table(DSL.name("nucleo_financiero", "instrumento_fondeo"))
                        .as("i"))
                .on(DSL.field("i.id", UUID.class).eq(DSL.field("o.instrumento_destino_id", UUID.class)))
                .where(condicion)
                .orderBy(
                        DSL.field("o.solicitada_en", OffsetDateTime.class).desc(),
                        DSL.field("o.id", UUID.class).desc())
                .limit(limite)
                .fetch(MisRetirosRepositorio::aRetiro);
    }

    private static MiRetiro aRetiro(Record f) {
        Moneda moneda = Moneda.valueOf(f.get("moneda", String.class).strip());
        return new MiRetiro(
                f.get("id", UUID.class),
                f.get("estado", String.class),
                Dinero.de(f.get("solicitado", BigDecimal.class), moneda),
                Dinero.de(f.get("costo", BigDecimal.class), moneda),
                Dinero.de(f.get("neto", BigDecimal.class), moneda),
                f.get("solicitada", OffsetDateTime.class),
                Optional.ofNullable(f.get("resuelta", OffsetDateTime.class)),
                f.get("entidad", String.class),
                f.get("enmascarado", String.class));
    }
}
