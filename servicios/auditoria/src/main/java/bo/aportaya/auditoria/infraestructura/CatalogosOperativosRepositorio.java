package bo.aportaya.auditoria.infraestructura;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.table;

import bo.aportaya.auditoria.dominio.CamposDeElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoDetalle;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoResumen;
import bo.aportaya.auditoria.web.generado.modelo.ElementoCatalogoOperativo;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * H5.S2 / L12 · Catalogos operativos persistidos en {@code auditoria.catalogo_operativo} y
 * {@code auditoria.elemento_catalogo_operativo}. Before L12 they lived in memory and every change was lost on restart.
 *
 * <p>The API id of an element is its {@code clave} (stable: {@code hg-1} for seeded rows, a UUID for new ones). Rows
 * with {@code dado_de_baja_en} set are a logical delete: they are never listed nor counted, and never edited again.
 * Every write carries its precondition in the {@code UPDATE} (version and not-deleted), not in a previous read.
 */
@Component
public class CatalogosOperativosRepositorio {

    private static final Table<Record> CAT = table(name("auditoria", "catalogo_operativo"));
    private static final Table<Record> ELEM = table(name("auditoria", "elemento_catalogo_operativo"));
    private static final Field<UUID> CAT_ID = field(name("id"), UUID.class);
    private static final Field<String> CAT_CODIGO = field(name("codigo"), String.class);
    private static final Field<UUID> E_ID = field(name("id"), UUID.class);
    private static final Field<UUID> E_CAT = field(name("catalogo_operativo_id"), UUID.class);
    private static final Field<String> E_CLAVE = field(name("clave"), String.class);
    private static final Field<String> E_CODIGO = field(name("codigo"), String.class);
    private static final Field<String> E_NOMBRE = field(name("nombre"), String.class);
    private static final Field<String> E_DESC = field(name("descripcion"), String.class);
    private static final Field<Boolean> E_ACTIVO = field(name("activo"), Boolean.class);
    private static final Field<Integer> E_ORDEN = field(name("orden"), Integer.class);
    private static final Field<JSONB> E_ATRIB = field(name("atributos"), JSONB.class);
    private static final Field<OffsetDateTime> E_VIGENTE = field(name("vigente_desde"), OffsetDateTime.class);
    private static final Field<OffsetDateTime> E_ACT_EN = field(name("actualizado_en"), OffsetDateTime.class);
    private static final Field<UUID> E_ACT_POR = field(name("actualizado_por"), UUID.class);
    private static final Field<OffsetDateTime> E_BAJA = field(name("dado_de_baja_en"), OffsetDateTime.class);
    private static final Field<Integer> E_VERSION = field(name("version"), Integer.class);
    private static final Condition VIVO = E_BAJA.isNull();

    /** An element row plus the internal ids the use case needs for the audit trail. */
    public record Fila(UUID id, UUID catalogoId, ElementoCatalogoOperativo elemento) {}

    private final ObjectMapper mapper;

    public CatalogosOperativosRepositorio(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public List<CatalogoOperativoResumen> listarCatalogos(DSLContext dsl) {
        return dsl.select(DSL.asterisk()).from(CAT).orderBy(CAT_CODIGO).fetch().stream()
                .map(r -> MapeoDeCatalogoOperativo.resumen(r, contar(dsl, r.get(CAT_ID))))
                .toList();
    }

    public Optional<CatalogoOperativoDetalle> consultarCatalogo(DSLContext dsl, String codigo) {
        return dsl.select(DSL.asterisk())
                .from(CAT)
                .where(CAT_CODIGO.eq(codigo))
                .fetchOptional()
                .map(r -> MapeoDeCatalogoOperativo.detalle(r, contar(dsl, r.get(CAT_ID))));
    }

    public Optional<UUID> idDeCatalogo(DSLContext dsl, String codigo) {
        return dsl.select(CAT_ID).from(CAT).where(CAT_CODIGO.eq(codigo)).fetchOptional(CAT_ID);
    }

    public List<ElementoCatalogoOperativo> listarElementos(
            DSLContext dsl, UUID catalogoId, String catalogoCodigo, Boolean activo, String termino) {
        Condition c = E_CAT.eq(catalogoId).and(VIVO);
        if (activo != null) c = c.and(E_ACTIVO.eq(activo));
        if (termino != null && !termino.isBlank()) {
            String patron = "%" + termino.trim().toLowerCase() + "%";
            c = c.and(DSL.lower(E_CODIGO)
                    .like(patron)
                    .or(DSL.lower(E_NOMBRE).like(patron))
                    .or(DSL.lower(E_DESC).like(patron)));
        }
        return dsl.selectFrom(ELEM).where(c).orderBy(E_ORDEN, E_CODIGO).fetch().stream()
                .map(r -> elemento(r, catalogoCodigo))
                .toList();
    }

    /** The element by its API id, including a logically deleted one (the use case decides what that means). */
    public Optional<Fila> buscar(DSLContext dsl, UUID catalogoId, String catalogoCodigo, String clave) {
        return dsl.selectFrom(ELEM)
                .where(E_CAT.eq(catalogoId).and(E_CLAVE.eq(clave)))
                .fetchOptional()
                .map(r -> new Fila(r.get(E_ID), catalogoId, elemento(r, catalogoCodigo)));
    }

    public boolean estaDadoDeBaja(DSLContext dsl, UUID elementoId) {
        return dsl.fetchExists(ELEM, E_ID.eq(elementoId).and(E_BAJA.isNotNull()));
    }

    /** Inserts the element; empty when the code already exists in the catalog (unique index, not a prior SELECT). */
    public Optional<UUID> insertar(
            DSLContext dsl, UUID catalogoId, CamposDeElementoCatalogo d, UUID actor, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        return dsl.insertInto(ELEM)
                .set(E_ID, id)
                .set(E_CAT, catalogoId)
                .set(E_CLAVE, id.toString())
                .set(E_CODIGO, d.codigo())
                .set(E_NOMBRE, d.nombre())
                .set(E_DESC, d.descripcion())
                .set(E_ACTIVO, d.activo())
                .set(E_ORDEN, d.orden())
                .set(E_VIGENTE, ahora)
                .set(E_ACT_EN, ahora)
                .set(E_ACT_POR, actor)
                .onConflictDoNothing()
                .returningResult(E_ID)
                .fetchOptional(E_ID);
    }

    /** Edits name, description and order when the version still matches and the element is not deleted. */
    public boolean editar(
            DSLContext dsl, UUID id, CamposDeElementoCatalogo d, int version, UUID actor, OffsetDateTime ahora) {
        return dsl.update(ELEM)
                        .set(E_NOMBRE, d.nombre())
                        .set(E_DESC, d.descripcion())
                        .set(E_ORDEN, d.orden())
                        .set(E_ACT_EN, ahora)
                        .set(E_ACT_POR, actor)
                        .set(E_VERSION, E_VERSION.plus(1))
                        .where(E_ID.eq(id).and(E_VERSION.eq(version)).and(VIVO))
                        .execute()
                == 1;
    }

    public boolean cambiarEstado(DSLContext dsl, UUID id, boolean activo, UUID actor, OffsetDateTime ahora) {
        return dsl.update(ELEM)
                        .set(E_ACTIVO, activo)
                        .set(E_ACT_EN, ahora)
                        .set(E_ACT_POR, actor)
                        .set(E_VERSION, E_VERSION.plus(1))
                        .where(E_ID.eq(id).and(VIVO))
                        .execute()
                == 1;
    }

    public boolean darDeBaja(DSLContext dsl, UUID id, UUID actor, OffsetDateTime ahora) {
        return dsl.update(ELEM)
                        .set(E_BAJA, ahora)
                        .set(E_ACTIVO, false)
                        .set(E_ACT_EN, ahora)
                        .set(E_ACT_POR, actor)
                        .set(E_VERSION, E_VERSION.plus(1))
                        .where(E_ID.eq(id).and(VIVO))
                        .execute()
                == 1;
    }

    private int[] contar(DSLContext dsl, UUID catalogoId) {
        Record r = dsl.select(DSL.count(), DSL.count().filterWhere(E_ACTIVO.isTrue()))
                .from(ELEM)
                .where(E_CAT.eq(catalogoId).and(VIVO))
                .fetchOne();
        return new int[] {r.get(0, Integer.class), r.get(1, Integer.class)};
    }

    private ElementoCatalogoOperativo elemento(Record r, String catalogoCodigo) {
        ElementoCatalogoOperativo e = new ElementoCatalogoOperativo();
        e.setId(r.get(E_CLAVE));
        e.setCatalogoCodigo(catalogoCodigo);
        e.setCodigo(r.get(E_CODIGO));
        e.setNombre(r.get(E_NOMBRE));
        e.setDescripcion(r.get(E_DESC));
        e.setActivo(r.get(E_ACTIVO));
        e.setOrden(r.get(E_ORDEN));
        e.setVigenteDesde(r.get(E_VIGENTE));
        e.setActualizadoEn(r.get(E_ACT_EN));
        UUID por = r.get(E_ACT_POR);
        e.setActualizadoPor(por != null ? por.toString() : "SISTEMA");
        e.setVersion(r.get(E_VERSION));
        JSONB atributos = r.get(E_ATRIB);
        if (atributos != null) e.setAtributos(leer(atributos.data()));
        return e;
    }

    private Map<String, Object> leer(String json) {
        try {
            return mapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("atributos no es un objeto JSON", e);
        }
    }
}
