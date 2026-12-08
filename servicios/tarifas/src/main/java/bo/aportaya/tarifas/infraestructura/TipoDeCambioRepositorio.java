package bo.aportaya.tarifas.infraestructura;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.puertos.FuenteDeTipoDeCambio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code catalogo.tipo_cambio}, SOLO LECTURA (catalogo compartido; lo carga quien tiene la fuente, con su procedencia).
 * La ultima cotizacion de la fuente configurada con {@code fecha <= hasta}: nunca se escribe ni se completa aca.
 */
@Component
public class TipoDeCambioRepositorio {

    public Optional<TipoDeCambioOficial> ultimo(
            DSLContext dsl, Moneda origen, Moneda destino, LocalDate hasta, String fuente) {
        return dsl.select(
                        DSL.field("tipo_cambio", BigDecimal.class),
                        DSL.field("fecha", LocalDate.class),
                        DSL.field("fuente", String.class))
                .from(DSL.table(DSL.name("catalogo", "tipo_cambio")))
                .where(DSL.field("moneda_origen", String.class).eq(origen.name()))
                .and(DSL.field("moneda_destino", String.class).eq(destino.name()))
                .and(DSL.field("fuente", String.class).eq(fuente))
                .and(DSL.field("fecha", LocalDate.class).le(hasta))
                .orderBy(DSL.field("fecha").desc())
                .limit(1)
                .fetchOptional(f -> new TipoDeCambioOficial(
                        origen,
                        destino,
                        f.get(0, BigDecimal.class),
                        f.get(1, LocalDate.class),
                        f.get(2, String.class)));
    }

    /** El puerto atado a una transaccion en curso y a la fuente configurada. */
    public FuenteDeTipoDeCambio fuente(DSLContext dsl, String fuente) {
        return (origen, destino, hasta) -> ultimo(dsl, origen, destino, hasta, fuente);
    }
}
