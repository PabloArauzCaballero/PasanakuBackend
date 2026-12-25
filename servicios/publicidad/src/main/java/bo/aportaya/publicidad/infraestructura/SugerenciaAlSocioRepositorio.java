package bo.aportaya.publicidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code sugerencia_socio} (MKT Ola 1, CU-142, R-PUB-11).
 *
 * <p>La compra que habilita la sugerencia la elige la ESCRITURA: el {@code INSERT ... SELECT} toma la compra entregada
 * mas reciente de quien sugiere con ese socio. La persona no manda ningun identificador de compra, asi que no hay nada
 * que manipular; sin compra entregada se insertan cero filas, y el trigger de R-PUB-11 lo vuelve a exigir. Listar no
 * cambia nada (1.4.0); marcar como leidas es un {@code UPDATE} aparte con la precondicion {@code estado = 'RECIBIDA'}.
 */
@Component
public class SugerenciaAlSocioRepositorio {

    public Optional<Sugerencia> porClave(DSLContext dsl, String clave) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT * FROM publicidad.sugerencia_socio WHERE clave_idempotencia = ?", clave))
                .map(SugerenciaAlSocioRepositorio::sugerencia);
    }

    public Optional<Sugerencia> ver(DSLContext dsl, UUID sugerenciaId) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT * FROM publicidad.sugerencia_socio WHERE id = ?::uuid", sugerenciaId))
                .map(SugerenciaAlSocioRepositorio::sugerencia);
    }

    /** Si el socio existe y esta ACTIVO: lo unico que se pregunta de el (nunca su documento ni su contacto). */
    public boolean socioActivo(DSLContext dsl, UUID socioId) {
        return dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM publicidad.socio_comercial WHERE id = ?::uuid AND estado = 'ACTIVO')",
                        socioId)
                .get(0, Boolean.class);
    }

    /** Inserta la sugerencia RECIBIDA atada a la compra entregada mas reciente; falso si no hay ninguna. */
    public boolean insertarConLaUltimaCompra(DSLContext dsl, NuevaSugerencia n) {
        return dsl.execute(
                        """
                        INSERT INTO publicidad.sugerencia_socio
                            (id, socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto,
                             texto_filtrado, estado, clave_idempotencia, creada_en)
                        SELECT ?::uuid, c.socio_comercial_id, c.id, c.comprada_por, ?, ?, ?, ?, 'RECIBIDA', ?,
                               ?::timestamptz
                          FROM publicidad.compra_a_aliado c
                         WHERE c.socio_comercial_id = ?::uuid AND c.comprada_por = ?::uuid
                           AND c.estado IN ('ENTREGA_CONFIRMADA', 'PAGADA')
                         ORDER BY c.creada_en DESC, c.id DESC
                         LIMIT 1
                        ON CONFLICT DO NOTHING
                        """,
                        n.id(),
                        n.tipo(),
                        n.estrellas(),
                        n.texto(),
                        n.textoFiltrado(),
                        n.clave(),
                        n.ahora(),
                        n.socioId(),
                        n.actor())
                == 1;
    }

    /** Las que recibio el socio (sin las OCULTAS), de la mas nueva a la mas vieja con desempate por id. */
    public List<Sugerencia> delSocio(
            DSLContext dsl, UUID socioId, Optional<OffsetDateTime> antesDe, Optional<UUID> antesDeId, int n) {
        return pagina(dsl, DEL_SOCIO, socioId, antesDe, antesDeId, n);
    }

    /** Las que envio la persona, en cualquier estado. */
    public List<Sugerencia> deLaPersona(
            DSLContext dsl, UUID persona, Optional<OffsetDateTime> antesDe, Optional<UUID> antesDeId, int n) {
        return pagina(dsl, DE_LA_PERSONA, persona, antesDe, antesDeId, n);
    }

    /**
     * RECIBIDA → LEIDA de las de esa lista que son DE ESE SOCIO (1.4.0, {@code marcarSugerenciasLeidas}). Un id ajeno,
     * inexistente o ya LEIDA/OCULTA no cambia nada: la precondicion va en el UPDATE, asi que repetir la misma lista
     * devuelve 0. Devuelve cuantas cambiaron.
     */
    public int marcarLeidas(DSLContext dsl, UUID socioId, List<UUID> ids) {
        if (ids.isEmpty()) {
            return 0;
        }
        return dsl.execute(
                """
                UPDATE publicidad.sugerencia_socio SET estado = 'LEIDA'
                 WHERE socio_comercial_id = ?::uuid AND id = ANY (?::uuid[]) AND estado = 'RECIBIDA'
                """,
                socioId,
                (Object) ids.toArray(UUID[]::new));
    }

    // `sentencia` es una de las dos constantes de abajo, completa y fija (prohibicion 2); el cursor va por bind.
    private static List<Sugerencia> pagina(
            DSLContext dsl,
            String sentencia,
            UUID id,
            Optional<OffsetDateTime> antesDe,
            Optional<UUID> antesDeId,
            int n) {
        OffsetDateTime fecha = antesDeId.isPresent() ? antesDe.orElse(null) : null;
        UUID desdeId = fecha == null ? null : antesDeId.get();
        return dsl.fetch(sentencia, id, fecha, fecha, desdeId, n).map(SugerenciaAlSocioRepositorio::sugerencia);
    }

    private static final String DEL_SOCIO =
            """
            SELECT * FROM publicidad.sugerencia_socio
             WHERE socio_comercial_id = ?::uuid AND estado <> 'OCULTA'
               AND (?::timestamptz IS NULL OR (creada_en, id) < (?::timestamptz, ?::uuid))
             ORDER BY creada_en DESC, id DESC LIMIT ?
            """;

    private static final String DE_LA_PERSONA =
            """
            SELECT * FROM publicidad.sugerencia_socio
             WHERE sugerida_por = ?::uuid
               AND (?::timestamptz IS NULL OR (creada_en, id) < (?::timestamptz, ?::uuid))
             ORDER BY creada_en DESC, id DESC LIMIT ?
            """;

    private static Sugerencia sugerencia(Record f) {
        return new Sugerencia(
                f.get("id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("compra_a_aliado_id", UUID.class),
                f.get("sugerida_por", UUID.class),
                f.get("tipo", String.class),
                f.get("estrellas", Integer.class),
                f.get("texto", String.class),
                f.get("texto_filtrado", Boolean.class),
                f.get("estado", String.class),
                f.get("clave_idempotencia", String.class),
                f.get("creada_en", OffsetDateTime.class));
    }

    /** Lo que se inserta. {@code texto} ya viene filtrado. */
    public record NuevaSugerencia(
            UUID id,
            UUID socioId,
            UUID actor,
            String tipo,
            int estrellas,
            String texto,
            boolean textoFiltrado,
            String clave,
            OffsetDateTime ahora) {}

    public record Sugerencia(
            UUID id,
            UUID socioId,
            UUID compraId,
            UUID sugeridaPor,
            String tipo,
            int estrellas,
            String texto,
            boolean textoFiltrado,
            String estado,
            String clave,
            OffsetDateTime creadaEn) {}
}
