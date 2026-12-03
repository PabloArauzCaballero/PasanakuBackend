package bo.aportaya.transparencia.infraestructura;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/**
 * ADR-059 · Los componentes de UN puntaje, para explicar el puntaje con que se ordeno el cobro. Separado de
 * {@link ReputacionRepositorio} (que escribe y cierra la vigencia del puntaje, R9-01) para que ninguno de los dos llegue
 * al limite de tamano del barrido; la lectura es la misma que estaba alli.
 */
public final class ComponentesDelPuntaje {

    private ComponentesDelPuntaje() {}

    /**
     * Los componentes de un puntaje (codigo del factor y su contribucion), ordenados por codigo para que dos lecturas
     * del mismo puntaje salgan iguales.
     */
    public static List<Componente> de(DSLContext dsl, UUID puntajeId) {
        return dsl.select(DSL.field("codigo_factor", String.class), DSL.field("contribucion", BigDecimal.class))
                .from(DSL.table(DSL.name("transparencia", "componente_score")))
                .where(DSL.field("puntaje_id", UUID.class).eq(puntajeId))
                .orderBy(DSL.field("codigo_factor"))
                .fetch(f ->
                        new Componente(f.get("codigo_factor", String.class), f.get("contribucion", BigDecimal.class)));
    }

    /** Un factor del puntaje y cuanto aporta. */
    public record Componente(String codigo, BigDecimal contribucion) {}
}
