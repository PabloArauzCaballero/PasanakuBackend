package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.AvisoRecibido;
import bo.aportaya.notificaciones.dominio.AvisosSinLeer;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * La lectura de {@code bandeja_entrada} por su dueno.
 *
 * <p>Toda consulta filtra por la persona ADEMAS de la politica de fila: la politica deja ver la bandeja de cualquiera a los
 * roles privilegiados, y un operador que tambien es participante no puede encontrarse avisos ajenos en su telefono.
 *
 * <p>Lo comercial se reconoce por su TIPO ({@link #AVISO_COMERCIAL}) y no por la categoria {@code COMERCIAL}, que tambien
 * tienen el sorteo o el turno proximo de un grupo.
 *
 * <p>Un codigo de un solo uso no se lista: quien use una sesion abierta ajena no puede leer ahi el segundo factor.
 */
@Component
public class BandejaRepositorio {

    public static final String AVISO_COMERCIAL = "AVISO_COMERCIAL";

    /** El hecho del catalogo con el que se guarda un aviso comercial. */
    public Optional<HechoComercial> eventoComercial(DSLContext dsl) {
        return dsl.select(DSL.field("id", UUID.class), DSL.field("categoria", String.class))
                .from(DSL.table(DSL.name("notificaciones", "evento_notificable")))
                .where(DSL.field("tipo", String.class).eq(AVISO_COMERCIAL))
                .fetchOptional(f -> new HechoComercial(f.value1(), f.value2()));
    }

    /** Su categoria es la que mira la base al rechazar un aviso suprimido (R-NOT-03). */
    public record HechoComercial(UUID id, String categoria) {}

    /** {@code comercial} nulo trae los dos grupos. */
    public List<AvisoRecibido> listar(
            DSLContext dsl, UUID usuarioId, Boolean comercial, int limite, OffsetDateTime antesDe, UUID antesDeId) {
        return dsl.resultQuery(
                        """
                        SELECT b.id, e.tipo = 'AVISO_COMERCIAL', b.titulo, b.resumen, b.url_accion, b.leida, n.creada_en
                          FROM notificaciones.bandeja_entrada b
                          JOIN notificaciones.notificacion n ON n.id = b.notificacion_id
                          JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                         WHERE b.usuario_id = ? AND NOT b.archivada AND e.tipo <> 'SEGUNDO_FACTOR_SOLICITADO'
                           AND (?::boolean IS NULL OR (e.tipo = 'AVISO_COMERCIAL') = ?::boolean)
                           AND (?::timestamptz IS NULL OR (n.creada_en, b.id) < (?::timestamptz, ?::uuid))
                         ORDER BY n.creada_en DESC, b.id DESC
                         LIMIT ?
                        """,
                        usuarioId,
                        comercial,
                        comercial,
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .fetch(f -> new AvisoRecibido(
                        f.get(0, UUID.class),
                        f.get(1, Boolean.class),
                        f.get(2, String.class),
                        f.get(3, String.class),
                        Optional.ofNullable(f.get(4, String.class)),
                        f.get(5, Boolean.class),
                        f.get(6, OffsetDateTime.class)));
    }

    public AvisosSinLeer sinLeer(DSLContext dsl, UUID usuarioId) {
        return dsl.resultQuery(
                        """
                        SELECT count(*) FILTER (WHERE e.tipo <> 'AVISO_COMERCIAL')::int,
                               count(*) FILTER (WHERE e.tipo = 'AVISO_COMERCIAL')::int
                          FROM notificaciones.bandeja_entrada b
                          JOIN notificaciones.notificacion n ON n.id = b.notificacion_id
                          JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                         WHERE b.usuario_id = ? AND NOT b.archivada AND e.tipo <> 'SEGUNDO_FACTOR_SOLICITADO'
                           AND NOT b.leida
                        """,
                        usuarioId)
                .fetchOne(f -> new AvisosSinLeer(f.get(0, Integer.class), f.get(1, Integer.class)));
    }

    /** Falso si no es suyo. Leerlo otra vez no cambia cuando lo leyo por primera vez. */
    public boolean marcarLeido(DSLContext dsl, UUID usuarioId, UUID avisoId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE notificaciones.bandeja_entrada SET leida = TRUE, leida_en = COALESCE(leida_en, ?::timestamptz)
                         WHERE id = ? AND usuario_id = ?
                        """,
                        ahora,
                        avisoId,
                        usuarioId)
                == 1;
    }

    public int marcarLeidosHasta(
            DSLContext dsl, UUID usuarioId, Boolean comercial, OffsetDateTime hasta, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE notificaciones.bandeja_entrada b SET leida = TRUE, leida_en = ?::timestamptz
                  FROM notificaciones.notificacion n
                  JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                 WHERE n.id = b.notificacion_id AND b.usuario_id = ? AND NOT b.leida AND n.creada_en <= ?::timestamptz
                   AND (?::boolean IS NULL OR (e.tipo = 'AVISO_COMERCIAL') = ?::boolean)
                """,
                ahora,
                usuarioId,
                hasta,
                comercial,
                comercial);
    }
}
