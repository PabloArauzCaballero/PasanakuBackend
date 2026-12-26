package bo.aportaya.publicidad.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code anuncio}, {@code impresion_anuncio}, {@code clic_anuncio} y {@code conversion_anuncio}. */
@Component
public class EntregaRepositorio {

    private static final String ESQUEMA = "publicidad";

    public UUID programarAnuncio(DSLContext dsl, UUID conjuntoId, UUID piezaId) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "anuncio")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("conjunto_anuncios_id", UUID.class), conjuntoId)
                .set(DSL.field("pieza_creativa_id", UUID.class), piezaId)
                .set(DSL.field("estado", String.class), "PROGRAMADO")
                .execute();
        return id;
    }

    public void marcarEnEntrega(DSLContext dsl, UUID anuncioId, OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name(ESQUEMA, "anuncio")))
                .set(DSL.field("estado", String.class), "EN_ENTREGA")
                .set(
                        DSL.field("iniciado_en", OffsetDateTime.class),
                        DSL.coalesce(DSL.field("iniciado_en", OffsetDateTime.class), DSL.val(ahora)))
                .where(DSL.field("id", UUID.class).eq(anuncioId))
                .and(DSL.field("estado", String.class).eq("PROGRAMADO"))
                .execute();
    }

    /**
     * Deja su lugar en el espacio y vuelve a la fila. Sin esto, al cambiar el mes volveria junto con quien entro en su
     * lugar y el espacio mostraria mas anuncios que su cupo.
     */
    public void soltarLugar(DSLContext dsl, UUID anuncioId) {
        dsl.update(DSL.table(DSL.name(ESQUEMA, "anuncio")))
                .set(DSL.field("estado", String.class), "PROGRAMADO")
                .where(DSL.field("id", UUID.class).eq(anuncioId))
                .and(DSL.field("estado", String.class).eq("EN_ENTREGA"))
                .execute();
    }

    /**
     * El conjunto que se agoto ayer vuelve a ACTIVO con su primera entrega de hoy (CU-113, paso 5). No hace falta un
     * trabajo a medianoche: lo que gasto hoy se suma de los hechos, y si le alcanza, compite.
     */
    public void renovarConjunto(DSLContext dsl, UUID conjuntoId) {
        dsl.update(DSL.table(DSL.name(ESQUEMA, "conjunto_anuncios")))
                .set(DSL.field("estado", String.class), "ACTIVO")
                .where(DSL.field("id", UUID.class).eq(conjuntoId))
                .and(DSL.field("estado", String.class).eq("AGOTADO"))
                .execute();
    }

    /** La impresion que ya cobro esa clave, si la hay: el reintento no vuelve a cobrar (regla 91.1.4). */
    public Optional<ImpresionCobrada> impresionDeLaClave(DSLContext dsl, String clave) {
        return dsl.resultQuery(
                        "SELECT id, anuncio_id, costo FROM publicidad.impresion_anuncio WHERE clave_idempotencia = ?",
                        clave)
                .fetchOptional(r -> new ImpresionCobrada(
                        r.get("id", UUID.class), r.get("anuncio_id", UUID.class), r.get("costo", BigDecimal.class)));
    }

    /**
     * Inserta la impresion; vacio si la clave ya la habia cobrado otra transaccion (indice UNIQUE parcial,
     * R-PUB-15): entre el SELECT y el INSERT entra el duplicado.
     */
    public Optional<UUID> registrarImpresion(
            DSLContext dsl,
            UUID anuncioId,
            UUID usuarioId,
            BigDecimal costo,
            String moneda,
            String clave,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        int filas = dsl.execute(
                """
                INSERT INTO publicidad.impresion_anuncio
                    (id, anuncio_id, usuario_id, mostrada_en, costo, moneda, clave_idempotencia)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?::timestamptz, ?::numeric, ?, ?)
                ON CONFLICT (clave_idempotencia) WHERE clave_idempotencia IS NOT NULL DO NOTHING
                """,
                id.toString(),
                anuncioId.toString(),
                usuarioId == null ? null : usuarioId.toString(),
                ahora.toString(),
                costo.toPlainString(),
                moneda,
                clave);
        return filas == 1 ? Optional.of(id) : Optional.empty();
    }

    public record ImpresionCobrada(UUID id, UUID anuncioId, BigDecimal costo) {}

    public record ClicCobrado(UUID id, BigDecimal costo) {}

    /** El clic que ya cobro esa clave, si lo hay. */
    public Optional<ClicCobrado> clicDeLaClave(DSLContext dsl, String clave) {
        return dsl.resultQuery("SELECT id, costo FROM publicidad.clic_anuncio WHERE clave_idempotencia = ?", clave)
                .fetchOptional(r -> new ClicCobrado(r.get("id", UUID.class), r.get("costo", BigDecimal.class)));
    }

    /** Si a esa vista ya se le cobro un toque (R-PUB-44). Se pregunta con el conjunto bloqueado. */
    public boolean yaSeCobroUnToque(DSLContext dsl, UUID impresionId) {
        return !dsl.fetch(
                        "SELECT 1 FROM publicidad.clic_anuncio WHERE impresion_id = ? AND costo > 0 LIMIT 1",
                        impresionId)
                .isEmpty();
    }

    /** Vacio si la clave ya habia cobrado un clic (R-PUB-16). */
    public Optional<UUID> registrarClic(
            DSLContext dsl,
            UUID impresionId,
            UUID usuarioId,
            BigDecimal costo,
            String moneda,
            String clave,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        int filas = dsl.execute(
                """
                INSERT INTO publicidad.clic_anuncio
                    (id, impresion_id, usuario_id, clic_en, costo, moneda, clave_idempotencia)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?::timestamptz, ?::numeric, ?, ?)
                ON CONFLICT (clave_idempotencia) WHERE clave_idempotencia IS NOT NULL DO NOTHING
                """,
                id.toString(),
                impresionId.toString(),
                usuarioId == null ? null : usuarioId.toString(),
                ahora.toString(),
                costo.toPlainString(),
                moneda,
                clave);
        return filas == 1 ? Optional.of(id) : Optional.empty();
    }

    public UUID registrarConversion(
            DSLContext dsl, UUID clicId, UUID impresionId, String tipo, UUID referenciaId, OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "conversion_anuncio")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("clic_id", UUID.class), clicId)
                .set(DSL.field("impresion_id", UUID.class), impresionId)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("referencia_id", UUID.class), referenciaId)
                .set(DSL.field("ocurrida_en", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    /** La impresion y el conjunto del que colgo: el clic se cobra con la puja de ese conjunto. */
    public Optional<Origen> origenDeLaImpresion(DSLContext dsl, UUID impresionId) {
        return dsl.select(
                        DSL.field("i.id", UUID.class),
                        DSL.field("cj.id", UUID.class).as("conjunto_id"),
                        DSL.field("c.id", UUID.class).as("campana_id"),
                        DSL.field("c.cuenta_publicitaria_id", UUID.class).as("cuenta_id"),
                        DSL.field("cj.modelo_puja", String.class),
                        DSL.field("cj.puja_maxima", BigDecimal.class),
                        DSL.field("cj.moneda", String.class))
                .from(DSL.table(DSL.name(ESQUEMA, "impresion_anuncio")).as("i"))
                .join(DSL.table(DSL.name(ESQUEMA, "anuncio")).as("a"))
                .on(DSL.field("a.id", UUID.class).eq(DSL.field("i.anuncio_id", UUID.class)))
                .join(DSL.table(DSL.name(ESQUEMA, "conjunto_anuncios")).as("cj"))
                .on(DSL.field("cj.id", UUID.class).eq(DSL.field("a.conjunto_anuncios_id", UUID.class)))
                .join(DSL.table(DSL.name(ESQUEMA, "campana_publicitaria")).as("c"))
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("cj.campana_publicitaria_id", UUID.class)))
                .where(DSL.field("i.id", UUID.class).eq(impresionId))
                .fetchOptional(f -> new Origen(
                        f.get("i.id", UUID.class),
                        f.get("conjunto_id", UUID.class),
                        f.get("campana_id", UUID.class),
                        f.get("cuenta_id", UUID.class),
                        f.get("cj.modelo_puja", String.class),
                        f.get("cj.puja_maxima", BigDecimal.class),
                        f.get("cj.moneda", String.class)));
    }

    /** La campana y la cuenta a la que se le carga lo que entrega un conjunto. */
    public Optional<Origen> origenDelConjunto(DSLContext dsl, UUID conjuntoId) {
        return dsl.select(
                        DSL.field("cj.id", UUID.class),
                        DSL.field("c.id", UUID.class).as("campana_id"),
                        DSL.field("c.cuenta_publicitaria_id", UUID.class).as("cuenta_id"),
                        DSL.field("cj.modelo_puja", String.class),
                        DSL.field("cj.puja_maxima", BigDecimal.class),
                        DSL.field("cj.moneda", String.class))
                .from(DSL.table(DSL.name(ESQUEMA, "conjunto_anuncios")).as("cj"))
                .join(DSL.table(DSL.name(ESQUEMA, "campana_publicitaria")).as("c"))
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("cj.campana_publicitaria_id", UUID.class)))
                .where(DSL.field("cj.id", UUID.class).eq(conjuntoId))
                .fetchOptional(f -> new Origen(
                        null,
                        f.get("cj.id", UUID.class),
                        f.get("campana_id", UUID.class),
                        f.get("cuenta_id", UUID.class),
                        f.get("cj.modelo_puja", String.class),
                        f.get("cj.puja_maxima", BigDecimal.class),
                        f.get("cj.moneda", String.class)));
    }

    public record Origen(
            UUID impresionId,
            UUID conjuntoId,
            UUID campanaId,
            UUID cuentaPublicitariaId,
            String modeloPuja,
            BigDecimal pujaMaxima,
            String moneda) {}
}
