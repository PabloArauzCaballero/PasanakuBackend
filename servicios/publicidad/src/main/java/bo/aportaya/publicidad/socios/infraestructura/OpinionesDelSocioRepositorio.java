package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.socios.dominio.MotorDeSentimiento.Termino;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Resena;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Sugerencia;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code resena_compra}, {@code sugerencia_socio}, {@code termino_sentimiento} y el conteo de ventas confirmadas para el
 * portal del socio (CU-150). Los agregados cuentan solo reseñas PUBLICADAS (como {@link CalificacionAgregada}); las
 * fechas del rango son dias de America/La_Paz. Paginado por (creada_en DESC, id DESC).
 */
@Component
public class OpinionesDelSocioRepositorio {

    private static final String RESENA =
            """
            SELECT id, publicacion_comercial_id, socio_comercial_id, estrellas_producto, estrellas_socio, texto,
                   texto_filtrado, estado_moderacion, respuesta_socio, respondida_en, creada_en
              FROM publicidad.resena_compra
            """;

    public List<Termino> terminos(DSLContext dsl) {
        return dsl.fetch(
                        "SELECT termino, polaridad, peso FROM publicidad.termino_sentimiento WHERE activo ORDER BY termino")
                .map(r -> new Termino(r.get(0, String.class), r.get(1, String.class), r.get(2, Integer.class)));
    }

    /** Las reseñas PUBLICADAS del socio creadas en [desde, hasta] (dias de La Paz). */
    public List<Resena> publicadasDelRango(DSLContext dsl, UUID socioId, LocalDate desde, LocalDate hasta) {
        return dsl.fetch(
                        RESENA
                                + """
                                 WHERE socio_comercial_id = ?::uuid AND estado_moderacion = 'PUBLICADA'
                                   AND (creada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ?::date AND ?::date
                                 ORDER BY creada_en, id
                                """,
                        socioId,
                        desde,
                        hasta)
                .map(OpinionesDelSocioRepositorio::resena);
    }

    /** Las reseñas del portal (no OCULTAS), por fecha descendente, desde el cursor. */
    public List<Resena> resenas(
            DSLContext dsl, UUID socioId, boolean sinResponder, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        RESENA
                                + """
                                 WHERE socio_comercial_id = ?::uuid AND estado_moderacion <> 'OCULTA'
                                   AND (NOT ? OR respuesta_socio IS NULL)
                                   AND (?::timestamptz IS NULL OR (creada_en, id) < (?::timestamptz, ?::uuid))
                                 ORDER BY creada_en DESC, id DESC LIMIT ?
                                """,
                        socioId,
                        sinResponder,
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(OpinionesDelSocioRepositorio::resena);
    }

    public Optional<Resena> resena(DSLContext dsl, UUID socioId, UUID resenaId) {
        return dsl.fetchOptional(RESENA + " WHERE id = ?::uuid AND socio_comercial_id = ?::uuid", resenaId, socioId)
                .map(OpinionesDelSocioRepositorio::resena);
    }

    /** El agregado de estrellas al socio de TODAS sus reseñas PUBLICADAS. */
    public CalificacionAgregada resumen(DSLContext dsl, UUID socioId) {
        var r = dsl.fetchOne(
                """
                SELECT count(*) FILTER (WHERE estrellas_socio = 1), count(*) FILTER (WHERE estrellas_socio = 2),
                       count(*) FILTER (WHERE estrellas_socio = 3), count(*) FILTER (WHERE estrellas_socio = 4),
                       count(*) FILTER (WHERE estrellas_socio = 5)
                  FROM publicidad.resena_compra WHERE socio_comercial_id = ?::uuid AND estado_moderacion = 'PUBLICADA'
                """,
                socioId);
        return new CalificacionAgregada(
                r.get(0, Long.class),
                r.get(1, Long.class),
                r.get(2, Long.class),
                r.get(3, Long.class),
                r.get(4, Long.class));
    }

    public List<Sugerencia> sugerencias(
            DSLContext dsl, UUID socioId, String estado, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        """
                        SELECT id, socio_comercial_id, tipo, estrellas, texto, texto_filtrado, estado, creada_en
                          FROM publicidad.sugerencia_socio
                         WHERE socio_comercial_id = ?::uuid AND estado <> 'OCULTA' AND (?::text IS NULL OR estado = ?)
                           AND (?::timestamptz IS NULL OR (creada_en, id) < (?::timestamptz, ?::uuid))
                         ORDER BY creada_en DESC, id DESC LIMIT ?
                        """,
                        socioId,
                        estado,
                        estado,
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(r -> new Sugerencia(
                        r.get("id", UUID.class),
                        r.get("socio_comercial_id", UUID.class),
                        r.get("tipo", String.class),
                        r.get("estrellas", Integer.class),
                        r.get("texto", String.class),
                        Boolean.TRUE.equals(r.get("texto_filtrado", Boolean.class)),
                        r.get("estado", String.class),
                        r.get("creada_en", OffsetDateTime.class)));
    }

    /** RECIBIDA → LEIDA; 1 si cambio, 0 si ya estaba leida o no es de ese socio. */
    public int marcarLeida(DSLContext dsl, UUID socioId, UUID sugerenciaId) {
        return dsl.execute(
                """
                UPDATE publicidad.sugerencia_socio SET estado = 'LEIDA'
                 WHERE id = ?::uuid AND socio_comercial_id = ?::uuid AND estado = 'RECIBIDA'
                """,
                sugerenciaId,
                socioId);
    }

    public boolean existeSugerencia(DSLContext dsl, UUID socioId, UUID sugerenciaId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("publicidad.sugerencia_socio")
                .where("id = ?::uuid AND socio_comercial_id = ?::uuid AND estado <> 'OCULTA'", sugerenciaId, socioId));
    }

    /** Sugerencias no OCULTAS del rango: recibidas, sin leer y su reparto de estrellas. */
    public Record sugerenciasDelRango(DSLContext dsl, UUID socioId, LocalDate desde, LocalDate hasta) {
        return dsl.fetchOne(
                """
                SELECT count(*) AS recibidas, count(*) FILTER (WHERE estado = 'RECIBIDA') AS sin_leer,
                       count(*) FILTER (WHERE estrellas = 1) AS e1, count(*) FILTER (WHERE estrellas = 2) AS e2,
                       count(*) FILTER (WHERE estrellas = 3) AS e3, count(*) FILTER (WHERE estrellas = 4) AS e4,
                       count(*) FILTER (WHERE estrellas = 5) AS e5
                  FROM publicidad.sugerencia_socio
                 WHERE socio_comercial_id = ?::uuid AND estado <> 'OCULTA'
                   AND (creada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ?::date AND ?::date
                """,
                socioId,
                desde,
                hasta);
    }

    /** Compras ENTREGA_CONFIRMADA o PAGADA del rango: una CANTIDAD, nunca un importe (regla 91.1.5). */
    public int ventasConfirmadas(DSLContext dsl, UUID socioId, LocalDate desde, LocalDate hasta) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) FROM publicidad.compra_a_aliado
                         WHERE socio_comercial_id = ?::uuid AND estado IN ('ENTREGA_CONFIRMADA', 'PAGADA')
                           AND (creada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ?::date AND ?::date
                        """,
                        socioId,
                        desde,
                        hasta)
                .get(0, Integer.class);
    }

    private static Resena resena(Record r) {
        return new Resena(
                r.get("id", UUID.class),
                r.get("publicacion_comercial_id", UUID.class),
                r.get("socio_comercial_id", UUID.class),
                r.get("estrellas_producto", Integer.class),
                r.get("estrellas_socio", Integer.class),
                r.get("texto", String.class),
                Boolean.TRUE.equals(r.get("texto_filtrado", Boolean.class)),
                r.get("estado_moderacion", String.class),
                r.get("respuesta_socio", String.class),
                r.get("respondida_en", OffsetDateTime.class),
                r.get("creada_en", OffsetDateTime.class));
    }
}
