package bo.aportaya.auditoria.infraestructura;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.name;

import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoDetalle;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoResumen;
import java.time.OffsetDateTime;
import org.jooq.Field;
import org.jooq.Record;

/** Maps a {@code auditoria.catalogo_operativo} row (plus its live element counts) to the contract models. */
final class MapeoDeCatalogoOperativo {

    private static final Field<String> CODIGO = field(name("codigo"), String.class);
    private static final Field<String> NOMBRE = field(name("nombre"), String.class);
    private static final Field<String> DUENO = field(name("dueno"), String.class);
    private static final Field<String> VERSION = field(name("version"), String.class);
    private static final Field<String> ESTADO = field(name("estado"), String.class);
    private static final Field<String> DESCRIPCION = field(name("descripcion"), String.class);
    private static final Field<String> TABLA = field(name("tabla_fisica"), String.class);
    private static final Field<String> BASE = field(name("base_normativa"), String.class);
    private static final Field<OffsetDateTime> VIGENTE = field(name("vigente_desde"), OffsetDateTime.class);

    private MapeoDeCatalogoOperativo() {}

    /** {@code conteo} is {total, activos}, counting only elements that are not logically deleted. */
    static CatalogoOperativoResumen resumen(Record r, int[] conteo) {
        CatalogoOperativoResumen c = new CatalogoOperativoResumen();
        c.setCodigo(r.get(CODIGO));
        c.setNombre(r.get(NOMBRE));
        c.setDueno(r.get(DUENO));
        c.setVersion(r.get(VERSION));
        c.setTotalElementos(conteo[0]);
        c.setElementosActivos(conteo[1]);
        c.setVigenteDesde(r.get(VIGENTE));
        c.setEstado(CatalogoOperativoResumen.EstadoEnum.fromValue(r.get(ESTADO)));
        c.setDescripcion(r.get(DESCRIPCION));
        return c;
    }

    static CatalogoOperativoDetalle detalle(Record r, int[] conteo) {
        CatalogoOperativoDetalle d = new CatalogoOperativoDetalle();
        d.setCodigo(r.get(CODIGO));
        d.setNombre(r.get(NOMBRE));
        d.setDueno(r.get(DUENO));
        d.setVersion(r.get(VERSION));
        d.setTotalElementos(conteo[0]);
        d.setElementosActivos(conteo[1]);
        d.setVigenteDesde(r.get(VIGENTE));
        d.setEstado(CatalogoOperativoDetalle.EstadoEnum.fromValue(r.get(ESTADO)));
        d.setDescripcion(r.get(DESCRIPCION));
        d.setTablaFisica(r.get(TABLA));
        d.setBaseNormativa(r.get(BASE));
        return d;
    }
}
