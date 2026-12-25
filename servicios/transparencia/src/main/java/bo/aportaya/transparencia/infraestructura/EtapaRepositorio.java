package bo.aportaya.transparencia.infraestructura;

import bo.aportaya.transparencia.dominio.EtapasDeReputacion;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code etapa} y {@code desbloqueo_etapa}: el catalogo de etapas de cada modelo de scoring.
 *
 * <p>Las etapas cuelgan del modelo (R-REP-07): si un modelo nuevo cambia la escala, trae sus
 * propias etapas en vez de reinterpretar las del anterior. Por eso se leen siempre por
 * modelo, nunca «todas».
 *
 * <p>Es catalogo de solo lectura para el servicio: se escribe con la semilla
 * ({@code infra/seeders/minimos/16-reputacion-y-scoring.json}), nunca desde una operacion.
 */
@Component
public class EtapaRepositorio {

    /** Las etapas del modelo, de la mas baja a la mas alta, con su desbloqueo si lo tienen. */
    public List<EtapasDeReputacion.Etapa> etapasDelModelo(DSLContext dsl, UUID modeloId) {
        var etapa = DSL.table(DSL.name("transparencia", "etapa")).as("a");
        var desbloqueo =
                DSL.table(DSL.name("transparencia", "desbloqueo_etapa")).as("d");
        return dsl.select(
                        DSL.field(DSL.name("a", "codigo"), String.class),
                        DSL.field(DSL.name("a", "nombre"), String.class),
                        DSL.field(DSL.name("a", "orden"), Short.class),
                        DSL.field(DSL.name("a", "desde"), BigDecimal.class),
                        DSL.field(DSL.name("a", "hasta"), BigDecimal.class),
                        DSL.field(DSL.name("d", "cupos_max"), Short.class),
                        DSL.field(DSL.name("d", "aporte_max"), BigDecimal.class),
                        DSL.field(DSL.name("d", "moneda"), String.class),
                        DSL.field(DSL.name("d", "estado"), String.class))
                .from(etapa)
                .leftJoin(desbloqueo)
                .on(DSL.field(DSL.name("d", "etapa_id"), UUID.class).eq(DSL.field(DSL.name("a", "id"), UUID.class)))
                .where(DSL.field(DSL.name("a", "modelo_id"), UUID.class).eq(modeloId))
                .orderBy(DSL.field(DSL.name("a", "orden")).asc())
                .fetch(f -> {
                    Short cuposMax = f.get(5, Short.class);
                    var desbloqueoDeLaEtapa = cuposMax == null
                            ? null
                            : new EtapasDeReputacion.Desbloqueo(
                                    cuposMax,
                                    f.get(6, BigDecimal.class),
                                    f.get(7, String.class),
                                    f.get(8, String.class));
                    return new EtapasDeReputacion.Etapa(
                            f.get(0, String.class),
                            f.get(1, String.class),
                            f.get(2, Short.class),
                            f.get(3, BigDecimal.class),
                            f.get(4, BigDecimal.class),
                            desbloqueoDeLaEtapa);
                });
    }

    /**
     * D10: cuantas personas hay en cada etapa del modelo, SOLO el conteo. Una fila por etapa (con 0 si nadie), de la
     * mas baja a la mas alta. Cuenta puntajes VIGENTES calculados con ese modelo; las mismas fronteras que
     * {@link EtapasDeReputacion#ubicar}: {@code desde} incluido, {@code hasta} excluido, salvo la ultima que lo incluye.
     * Quien no tiene puntaje no se cuenta en ninguna: no se infiere su etapa. La lectura va con rol de sistema porque
     * la politica de fila de {@code puntaje_reputacion} deniega por omision, y lo que sale no identifica a nadie.
     */
    public List<ConteoDeEtapa> personasPorEtapa(DSLContext dsl, UUID modeloId) {
        return dsl.fetch(
                        """
                        SELECT a.codigo, a.nombre, a.orden, count(p.id) AS personas
                          FROM transparencia.etapa a
                          LEFT JOIN transparencia.puntaje_reputacion p
                            ON p.modelo_id = a.modelo_id
                           AND p.vigente_hasta IS NULL
                           AND p.puntaje >= a.desde
                           AND (p.puntaje < a.hasta
                                OR (a.orden = (SELECT max(u.orden) FROM transparencia.etapa u WHERE u.modelo_id = a.modelo_id)
                                    AND p.puntaje <= a.hasta))
                         WHERE a.modelo_id = ?
                         GROUP BY a.codigo, a.nombre, a.orden
                         ORDER BY a.orden
                        """,
                        modeloId)
                .map(f -> new ConteoDeEtapa(
                        f.get("codigo", String.class),
                        f.get("nombre", String.class),
                        f.get("orden", Short.class),
                        f.get("personas", Long.class)));
    }

    public record ConteoDeEtapa(String codigo, String nombre, short orden, long personas) {}

    /** El identificador del modelo que lleva esa version; vacio si la version no existe. */
    public Optional<UUID> modeloDeLaVersion(DSLContext dsl, String version) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("transparencia", "modelo_scoring")))
                .where(DSL.field("version", String.class).eq(version))
                .fetchOptional(f -> f.get(0, UUID.class));
    }
}
