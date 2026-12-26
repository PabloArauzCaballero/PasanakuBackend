package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.PlazosDeMedida;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** CU-134 · los dias que no corren para defenderse, del catalogo comun: los feriados nacionales. */
public final class FeriadosDeMedidas {

    /** Mas de lo que puede durar cualquier plazo de la politica. */
    private static final int DIAS = 120;

    private FeriadosDeMedidas() {}

    public static CalendarioHabil desde(DSLContext dsl, LocalDate dia) {
        var fecha = DSL.field(DSL.name("fecha"), LocalDate.class);
        var alcance = DSL.field(DSL.name("alcance"), String.class);
        var tabla = DSL.table(DSL.name("catalogo", "dia_no_habil"));
        var feriados = dsl.select(fecha)
                .from(tabla)
                .where(fecha.between(dia, dia.plusDays(DIAS)))
                .and(alcance.eq("NACIONAL"))
                .fetchSet(fecha);
        var anios = dsl.selectDistinct(DSL.year(fecha))
                .from(tabla)
                .where(alcance.eq("NACIONAL"))
                .fetchSet(0, Integer.class);
        return PlazosDeMedida.calendario(feriados, anios);
    }
}
