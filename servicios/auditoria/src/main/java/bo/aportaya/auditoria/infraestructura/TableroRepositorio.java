package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.AreaDeTablero;
import bo.aportaya.auditoria.dominio.IndicadorDisponible;
import bo.aportaya.auditoria.dominio.Tablero;
import bo.aportaya.auditoria.dominio.Tablero.Armado;
import bo.aportaya.auditoria.dominio.Tablero.Tarjeta;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** CU-240 y CU-241 · el armado de los tableros. La version es la condicion de cada escritura: cero filas, alguien guardo antes. */
@Repository
public class TableroRepositorio {

    private static final Table<Record> TABLERO = DSL.table(DSL.name("auditoria", "tablero"));
    private static final Table<Record> TARJETA = DSL.table(DSL.name("auditoria", "tarjeta_de_tablero"));
    private static final Table<Record> AREA = DSL.table(DSL.name("auditoria", "area_de_tablero"));
    private static final Field<UUID> ID = DSL.field("id", UUID.class);
    private static final Field<UUID> DUENO = DSL.field("dueno_id", UUID.class);
    private static final Field<UUID> TABLERO_ID = DSL.field("tablero_id", UUID.class);
    private static final Field<UUID> CLAVE = DSL.field("clave_idempotencia", UUID.class);
    private static final Field<Integer> VERSION = DSL.field("version", Integer.class);
    private static final Field<String> NOMBRE = DSL.field("nombre", String.class);
    private static final Field<String> GRANULARIDAD = DSL.field("granularidad", String.class);
    private static final Field<OffsetDateTime> ACTUALIZADO = DSL.field("actualizado_en", OffsetDateTime.class);

    public record Pagina(List<Tablero> tableros, int total) {}

    /** El catalogo vigente: de cada codigo, su definicion mas nueva. */
    public List<IndicadorDisponible> catalogo(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.fetch(
                        """
                        SELECT DISTINCT ON (codigo) codigo, familia, dueno_familia, formula FROM auditoria.definicion_indicador
                         WHERE vigente_desde <= CAST(? AS timestamptz)
                           AND (vigente_hasta IS NULL OR vigente_hasta > CAST(? AS timestamptz))
                         ORDER BY codigo, vigente_desde DESC, length(version) DESC, version DESC
                        """,
                        ahora,
                        ahora)
                .map(r -> new IndicadorDisponible(
                        r.get(0, String.class),
                        r.get(1, String.class),
                        r.get(2, String.class),
                        r.get(3, String.class)));
    }

    /** De a uno por persona: entre contar cuantos tiene y guardar otro no se mete un segundo pedido suyo. */
    public void deAUno(DSLContext dsl, UUID dueno) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtextextended('tableros:' || ?::text, 0))", dueno);
    }

    public int cuantosTiene(DSLContext dsl, UUID dueno) {
        return dsl.fetchCount(TABLERO, DUENO.eq(dueno));
    }

    public Optional<Tablero> porClave(DSLContext dsl, UUID dueno, UUID clave) {
        return leer(dsl, DUENO.eq(dueno).and(CLAVE.eq(clave))).stream().findFirst();
    }

    /** Propio, o compartido con alguna de esas areas. */
    public Optional<Tablero> visible(DSLContext dsl, UUID id, UUID quien, Set<AreaDeTablero> areas) {
        return leer(dsl, ID.eq(id).and(loVe(quien, areas))).stream().findFirst();
    }

    public Pagina visibles(DSLContext dsl, UUID quien, Set<AreaDeTablero> areas, int pagina, int limite) {
        List<UUID> ids = dsl.select(ID)
                .from(TABLERO)
                .where(loVe(quien, areas))
                .orderBy(DSL.when(DUENO.eq(quien), 0).otherwise(1), DSL.lower(NOMBRE), ID)
                .limit(limite)
                .offset((pagina - 1) * limite)
                .fetch(ID);
        Map<UUID, Tablero> porId = leer(dsl, ID.in(ids)).stream().collect(Collectors.toMap(Tablero::id, t -> t));
        return new Pagina(ids.stream().map(porId::get).toList(), dsl.fetchCount(TABLERO, loVe(quien, areas)));
    }

    public UUID crear(DSLContext dsl, UUID dueno, UUID clave, Armado armado, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(TABLERO)
                .set(ID, id)
                .set(DUENO, dueno)
                .set(CLAVE, clave)
                .set(NOMBRE, armado.nombre())
                .set(GRANULARIDAD, armado.granularidad())
                .set(DSL.field("creado_en", OffsetDateTime.class), ahora)
                .set(ACTUALIZADO, ahora)
                .set(VERSION, 1)
                .execute();
        ponerTarjetas(dsl, id, armado.tarjetas());
        return id;
    }

    public boolean cambiar(DSLContext dsl, UUID id, UUID dueno, int leida, Armado armado, OffsetDateTime ahora) {
        int filas = dsl.update(TABLERO)
                .set(NOMBRE, armado.nombre())
                .set(GRANULARIDAD, armado.granularidad())
                .set(ACTUALIZADO, ahora)
                .set(VERSION, leida + 1)
                .where(suyoYSinCambios(id, dueno, leida))
                .execute();
        if (filas == 1) {
            dsl.deleteFrom(TARJETA).where(TABLERO_ID.eq(id)).execute();
            ponerTarjetas(dsl, id, armado.tarjetas());
        }
        return filas == 1;
    }

    public boolean compartir(
            DSLContext dsl, UUID id, UUID dueno, int leida, Set<AreaDeTablero> areas, OffsetDateTime ahora) {
        int filas = dsl.update(TABLERO)
                .set(ACTUALIZADO, ahora)
                .set(VERSION, leida + 1)
                .where(suyoYSinCambios(id, dueno, leida))
                .execute();
        if (filas == 1) {
            dsl.deleteFrom(AREA).where(TABLERO_ID.eq(id)).execute();
            areas.forEach(a -> dsl.insertInto(AREA)
                    .set(ID, UUID.randomUUID())
                    .set(TABLERO_ID, id)
                    .set(DSL.field("area", String.class), a.name())
                    .execute());
        }
        return filas == 1;
    }

    /** Pasa a ser de otra persona, si nadie lo cambio desde que se leyo. */
    public boolean pasarA(DSLContext dsl, UUID id, int leida, UUID nuevoDueno, OffsetDateTime ahora) {
        return dsl.update(TABLERO)
                        .set(DUENO, nuevoDueno)
                        .set(ACTUALIZADO, ahora)
                        .set(VERSION, leida + 1)
                        .where(ID.eq(id).and(VERSION.eq(leida)))
                        .execute()
                == 1;
    }

    public boolean borrar(DSLContext dsl, UUID id, UUID dueno, int leida) {
        // La fila se toma primero: las tarjetas solo se borran si el tablero es suyo y nadie lo cambio.
        boolean suyo = dsl.select(ID)
                .from(TABLERO)
                .where(suyoYSinCambios(id, dueno, leida))
                .forUpdate()
                .fetchOptional()
                .isPresent();
        if (suyo) {
            dsl.deleteFrom(TARJETA).where(TABLERO_ID.eq(id)).execute();
            dsl.deleteFrom(AREA).where(TABLERO_ID.eq(id)).execute();
            dsl.deleteFrom(TABLERO).where(ID.eq(id)).execute();
        }
        return suyo;
    }

    private static Condition suyoYSinCambios(UUID id, UUID dueno, int leida) {
        return ID.eq(id).and(DUENO.eq(dueno)).and(VERSION.eq(leida));
    }

    private static Condition loVe(UUID quien, Set<AreaDeTablero> areas) {
        return DUENO.eq(quien)
                .or(ID.in(DSL.select(TABLERO_ID)
                        .from(AREA)
                        .where(DSL.field("area", String.class)
                                .in(areas.stream().map(Enum::name).toList()))));
    }

    private static void ponerTarjetas(DSLContext dsl, UUID id, List<Tarjeta> tarjetas) {
        for (int i = 0; i < tarjetas.size(); i++) {
            dsl.insertInto(TARJETA)
                    .set(ID, UUID.randomUUID())
                    .set(TABLERO_ID, id)
                    .set(DSL.field("orden", Integer.class), i)
                    .set(DSL.field("codigo", String.class), tarjetas.get(i).codigo())
                    .set(DSL.field("forma", String.class), tarjetas.get(i).forma())
                    .execute();
        }
    }

    private static List<Tablero> leer(DSLContext dsl, Condition cuales) {
        var filas = dsl.select(ID, DUENO, NOMBRE, GRANULARIDAD, VERSION, ACTUALIZADO)
                .from(TABLERO)
                .where(cuales)
                .fetch();
        List<UUID> ids = filas.getValues(ID);
        var tarjetas = dsl.select(TABLERO_ID, DSL.field("codigo", String.class), DSL.field("forma", String.class))
                .from(TARJETA)
                .where(TABLERO_ID.in(ids))
                .orderBy(TABLERO_ID, DSL.field("orden"))
                .fetchGroups(TABLERO_ID, r -> new Tarjeta(r.value2(), r.value3()));
        var areas = dsl.select(TABLERO_ID, DSL.field("area", String.class))
                .from(AREA)
                .where(TABLERO_ID.in(ids))
                .fetchGroups(TABLERO_ID, r -> AreaDeTablero.valueOf(r.value2()));
        return filas.map(f -> {
            var compartido = EnumSet.noneOf(AreaDeTablero.class);
            compartido.addAll(areas.getOrDefault(f.value1(), List.of()));
            return new Tablero(
                    f.value1(),
                    f.value2(),
                    new Armado(f.value3(), f.value4(), tarjetas.getOrDefault(f.value1(), List.of())),
                    compartido,
                    f.value5(),
                    f.value6());
        });
    }
}
