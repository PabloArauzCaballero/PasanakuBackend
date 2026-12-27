package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.SubastaDelEspacio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code campana_publicitaria}, {@code conjunto_anuncios} y sus catalogos. */
@Component
public class CampanaRepositorio {

    private static final String ESQUEMA = "publicidad";

    public void crear(
            DSLContext dsl,
            UUID id,
            UUID cuentaPublicitariaId,
            String nombre,
            String objetivo,
            BigDecimal presupuestoTotal,
            String moneda,
            OffsetDateTime inicio,
            OffsetDateTime fin,
            UUID creadaPor) {

        dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "campana_publicitaria")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("cuenta_publicitaria_id", UUID.class), cuentaPublicitariaId)
                .set(DSL.field("nombre", String.class), nombre)
                .set(DSL.field("objetivo", String.class), objetivo)
                .set(DSL.field("presupuesto_total", BigDecimal.class), presupuestoTotal)
                .set(DSL.field("presupuesto_consumido", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("fecha_inicio", OffsetDateTime.class), inicio)
                .set(DSL.field("fecha_fin", OffsetDateTime.class), fin)
                .set(DSL.field("estado", String.class), "EN_REVISION")
                .set(DSL.field("creada_por", UUID.class), creadaPor)
                .execute();
    }

    public UUID agregarConjunto(
            DSLContext dsl,
            UUID campanaId,
            UUID segmentoId,
            UUID espacioId,
            String nombre,
            BigDecimal presupuestoDiario,
            String moneda,
            BigDecimal pujaMaxima,
            String modeloPuja,
            Integer topePorPersonaDia) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "conjunto_anuncios")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("campana_publicitaria_id", UUID.class), campanaId)
                .set(DSL.field("segmento_audiencia_id", UUID.class), segmentoId)
                .set(DSL.field("espacio_publicitario_id", UUID.class), espacioId)
                .set(DSL.field("nombre", String.class), nombre)
                .set(DSL.field("presupuesto_diario", BigDecimal.class), presupuestoDiario)
                .set(DSL.field("tope_por_persona_dia", Integer.class), topePorPersonaDia)
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("puja_maxima", BigDecimal.class), pujaMaxima)
                .set(DSL.field("modelo_puja", String.class), modeloPuja)
                .set(DSL.field("estado", String.class), "PAUSADO")
                .execute();
        return id;
    }

    public Optional<Campana> bloqueada(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("cuenta_publicitaria_id", UUID.class),
                        DSL.field("presupuesto_total", BigDecimal.class),
                        DSL.field("presupuesto_consumido", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("aprobada_por", UUID.class),
                        DSL.field("creada_por", UUID.class))
                .from(DSL.table(DSL.name(ESQUEMA, "campana_publicitaria")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(f -> new Campana(
                        f.get("id", UUID.class),
                        f.get("cuenta_publicitaria_id", UUID.class),
                        f.get("presupuesto_total", BigDecimal.class),
                        f.get("presupuesto_consumido", BigDecimal.class),
                        f.get("moneda", String.class),
                        f.get("estado", String.class),
                        f.get("aprobada_por", UUID.class),
                        f.get("creada_por", UUID.class)));
    }

    /** Aprueba y deja entrar en entrega a sus conjuntos. */
    public boolean aprobar(DSLContext dsl, UUID campanaId, UUID aprobadaPor) {
        int filas = dsl.update(DSL.table(DSL.name(ESQUEMA, "campana_publicitaria")))
                .set(DSL.field("estado", String.class), "ACTIVA")
                .set(DSL.field("aprobada_por", UUID.class), aprobadaPor)
                .where(DSL.field("id", UUID.class).eq(campanaId))
                .and(DSL.field("estado", String.class).eq("EN_REVISION"))
                .execute();
        if (filas == 1) {
            dsl.update(DSL.table(DSL.name(ESQUEMA, "conjunto_anuncios")))
                    .set(DSL.field("estado", String.class), "ACTIVO")
                    .where(DSL.field("campana_publicitaria_id", UUID.class).eq(campanaId))
                    .execute();
        }
        return filas == 1;
    }

    /** Rechaza en revision. El motivo queda en el evento: la tabla no tiene columna. */
    public boolean rechazar(DSLContext dsl, UUID campanaId) {
        return dsl.update(DSL.table(DSL.name(ESQUEMA, "campana_publicitaria")))
                        .set(DSL.field("estado", String.class), "RECHAZADA")
                        .where(DSL.field("id", UUID.class).eq(campanaId))
                        .and(DSL.field("estado", String.class).eq("EN_REVISION"))
                        .execute()
                == 1;
    }

    /** Pausa y anota quien. La plataforma puede hacer suya la pausa del anunciante; al reves, no. */
    public boolean pausar(DSLContext dsl, UUID campanaId, UUID por, boolean laPlataforma) {
        return dsl.execute(
                        """
                        UPDATE publicidad.campana_publicitaria SET estado = 'PAUSADA', pausada_por = ?
                         WHERE id = ? AND (estado = 'ACTIVA' OR (estado = 'PAUSADA' AND ?))
                        """,
                        por,
                        campanaId,
                        laPlataforma)
                == 1;
    }

    /** Reanuda, solo desde PAUSADA. El anunciante, solo si la pauso el (regla 96.3.2: la condicion va en la escritura). */
    public boolean reanudar(DSLContext dsl, UUID campanaId, UUID por, boolean laPlataforma) {
        return dsl.execute(
                        """
                        UPDATE publicidad.campana_publicitaria SET estado = 'ACTIVA', pausada_por = NULL
                         WHERE id = ? AND estado = 'PAUSADA' AND (? OR pausada_por = ?)
                        """,
                        campanaId,
                        laPlataforma,
                        por)
                == 1;
    }

    public List<UUID> conjuntosDe(DSLContext dsl, UUID campanaId) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name(ESQUEMA, "conjunto_anuncios")))
                .where(DSL.field("campana_publicitaria_id", UUID.class).eq(campanaId))
                .fetch(f -> f.get("id", UUID.class));
    }

    public Optional<Espacio> espacio(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("codigo", String.class),
                        DSL.field("capacidad_maxima_simultanea", Short.class),
                        DSL.field("activo", Boolean.class))
                .from(DSL.table(DSL.name(ESQUEMA, "espacio_publicitario")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(f -> new Espacio(
                        f.get("id", UUID.class),
                        f.get("codigo", String.class),
                        f.get("capacidad_maxima_simultanea", Short.class),
                        f.get("activo", Boolean.class)));
    }

    public boolean existeSegmento(DSLContext dsl, UUID id) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name(ESQUEMA, "segmento_audiencia")))
                .where(DSL.field("id", UUID.class).eq(id)));
    }

    /**
     * Suma al consumido de la campana CON la precondicion en la escritura (regla 96.3.2, F1.L5.M29): solo suma si
     * {@code consumido + monto <= presupuesto_total}. Devuelve {@code false} si el tope no alcanza; la base sigue
     * acotando con {@code ck_campana_pub_consumo}, pero ya no es la que responde.
     */
    public boolean sumarConsumo(DSLContext dsl, UUID campanaId, BigDecimal monto) {
        var consumido = DSL.field("presupuesto_consumido", BigDecimal.class);
        return dsl.update(DSL.table(DSL.name(ESQUEMA, "campana_publicitaria")))
                        .set(consumido, consumido.plus(monto))
                        .where(DSL.field("id", UUID.class).eq(campanaId))
                        .and(consumido.plus(monto).le(DSL.field("presupuesto_total", BigDecimal.class)))
                        .execute()
                == 1;
    }

    /** Deja el conjunto sin entregar mas hoy. */
    public void agotarConjunto(DSLContext dsl, UUID conjuntoId) {
        dsl.update(DSL.table(DSL.name(ESQUEMA, "conjunto_anuncios")))
                .set(DSL.field("estado", String.class), "AGOTADO")
                .where(DSL.field("id", UUID.class).eq(conjuntoId))
                .and(DSL.field("estado", String.class).eq("ACTIVO"))
                .execute();
    }

    /** Termina la campana si lo que le queda no paga ni lo mas barato de sus conjuntos. */
    public void finalizarSiNoAlcanza(DSLContext dsl, UUID campanaId) {
        var queda = dsl.fetchOne(
                        "SELECT presupuesto_total - presupuesto_consumido FROM publicidad.campana_publicitaria WHERE id = ?",
                        campanaId)
                .get(0, BigDecimal.class);
        boolean alcanza = dsl
                .fetch(
                        "SELECT modelo_puja, puja_maxima FROM publicidad.conjunto_anuncios WHERE campana_publicitaria_id = ?",
                        campanaId)
                .stream()
                .map(f -> SubastaDelEspacio.costoPosible(
                        f.get("modelo_puja", String.class), f.get("puja_maxima", BigDecimal.class)))
                .anyMatch(costo -> costo.compareTo(queda) <= 0);
        if (queda.signum() <= 0 || !alcanza) {
            finalizar(dsl, campanaId);
        }
    }

    /** Detiene toda la campana: se acabo el presupuesto total, no el del dia. */
    public void finalizar(DSLContext dsl, UUID campanaId) {
        dsl.update(DSL.table(DSL.name(ESQUEMA, "campana_publicitaria")))
                .set(DSL.field("estado", String.class), "FINALIZADA")
                .where(DSL.field("id", UUID.class).eq(campanaId))
                .execute();
        dsl.update(DSL.table(DSL.name(ESQUEMA, "conjunto_anuncios")))
                .set(DSL.field("estado", String.class), "FINALIZADO")
                .where(DSL.field("campana_publicitaria_id", UUID.class).eq(campanaId))
                .execute();
    }

    public record Campana(
            UUID id,
            UUID cuentaPublicitariaId,
            BigDecimal presupuestoTotal,
            BigDecimal presupuestoConsumido,
            String moneda,
            String estado,
            UUID aprobadaPor,
            UUID creadaPor) {}

    public record Espacio(UUID id, String codigo, Short capacidadMaximaSimultanea, Boolean activo) {}
}
