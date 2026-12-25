package bo.aportaya.notificaciones.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.ResultQuery;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code destinatario_campana} y {@code permiso_marketing}. Las dos llevan politica de fila por persona: se usan solo
 * como proceso del sistema.
 */
@Component
public class DestinatarioDeCampanaRepositorio {

    /** Con permiso vigente, telefono activo y sin baja comercial. El filtro del publico se suma aparte. */
    private static final String ALCANZABLES =
            """
            SELECT cv.usuario_id, cv.identificador
              FROM notificaciones.canal_vinculado cv
              JOIN notificaciones.permiso_marketing pm
                ON pm.usuario_id = cv.usuario_id AND pm.canal = 'PUSH' AND pm.otorgado
              CROSS JOIN (VALUES (?::varchar)) AS elegido (publico)
             WHERE cv.tipo = 'PUSH' AND cv.estado = 'ACTIVO' AND cv.verificado
               AND NOT EXISTS (SELECT 1 FROM notificaciones.lista_supresion s
                                 JOIN notificaciones.canal_vinculado o ON o.identificador = s.identificador
                                WHERE o.usuario_id = cv.usuario_id AND s.activa
                                  AND s.categoria IN ('COMERCIAL', 'TODAS'))
               AND (elegido.publico = 'TODOS'
                    OR (elegido.publico IN ('ANDROID', 'IOS') AND cv.plataforma = elegido.publico)
                    OR (elegido.publico = 'TOCARON_ANTES'
                        AND EXISTS (SELECT 1 FROM notificaciones.destinatario_campana t
                                     WHERE t.usuario_id = cv.usuario_id AND t.tocado_en IS NOT NULL)))
            """;

    /** A quien se le puede mandar, en un solo lugar. Un publico desconocido no alcanza a nadie. */
    private static ResultQuery<Record> alcanzables(DSLContext dsl, String publico) {
        return dsl.resultQuery(ALCANZABLES, publico);
    }

    /** Cuantas personas recibirian hoy esa campana (sin contar el tope, que se mira al mandar). */
    public int alcance(DSLContext dsl, String publico) {
        return dsl.resultQuery("SELECT count(DISTINCT x.usuario_id)::int FROM ({0}) x", alcanzables(dsl, publico))
                .fetchOne(0, int.class);
    }

    /** La lista queda fija al empezar. Repetirlo no suma a nadie dos veces: unicidad por campana y persona. */
    public int preparar(DSLContext dsl, UUID campanaId, String publico) {
        return dsl.execute(
                """
                INSERT INTO notificaciones.destinatario_campana (id, campana_id, usuario_id, estado, intentos)
                SELECT gen_random_uuid(), {0}, x.usuario_id, 'PENDIENTE', 0
                  FROM (SELECT DISTINCT a.usuario_id FROM ({1}) a) x
                ON CONFLICT (campana_id, usuario_id) DO NOTHING
                """,
                DSL.val(campanaId), alcanzables(dsl, publico));
    }

    /** Un lote de las campanas en curso. Lo reclamado por un proceso que murio vuelve a tomarse cuando vence. */
    public List<UUID> reservar(DSLContext dsl, int cuantos, OffsetDateTime ahora, OffsetDateTime hasta) {
        return dsl.resultQuery(
                        """
                        UPDATE notificaciones.destinatario_campana d
                           SET estado = 'RECLAMADO', reservado_hasta = ?::timestamptz
                         WHERE d.id IN (
                               SELECT p.id FROM notificaciones.destinatario_campana p
                                 JOIN notificaciones.campana_push c ON c.id = p.campana_id AND c.estado = 'ENVIANDO'
                                WHERE p.estado IN ('PENDIENTE', 'RECLAMADO')
                                  AND (p.reservado_hasta IS NULL OR p.reservado_hasta < ?::timestamptz)
                                ORDER BY c.preparada_en, p.id
                                LIMIT ? FOR UPDATE OF p SKIP LOCKED)
                        RETURNING d.id
                        """,
                        hasta,
                        ahora,
                        cuantos)
                .fetch(0, UUID.class);
    }

    public record Envio(
            UUID id,
            UUID campanaId,
            UUID usuarioId,
            String estadoDeLaCampana,
            String titulo,
            String cuerpo,
            String ruta,
            int intentos) {}

    /** El envio reclamado por ESTE lote (misma marca), bloqueado; vacio si otra replica lo retomo. */
    public Optional<Envio> reclamado(DSLContext dsl, UUID id, OffsetDateTime marca) {
        return dsl.resultQuery(
                        """
                        SELECT d.id, d.campana_id, d.usuario_id, c.estado, c.titulo, c.cuerpo, c.ruta, d.intentos
                          FROM notificaciones.destinatario_campana d
                          JOIN notificaciones.campana_push c ON c.id = d.campana_id
                         WHERE d.id = ? AND d.estado = 'RECLAMADO' AND d.reservado_hasta = ?::timestamptz
                           FOR UPDATE OF d
                        """,
                        id,
                        marca)
                .fetchOptional(f -> new Envio(
                        f.get(0, UUID.class),
                        f.get(1, UUID.class),
                        f.get(2, UUID.class),
                        f.get(3, String.class),
                        f.get(4, String.class),
                        f.get(5, String.class),
                        f.get(6, String.class),
                        f.get(7, Integer.class)));
    }

    /** Un candado por persona: dos campanas a la vez no se saltean el tope. Dura lo que la transaccion. */
    public void bloquearPersona(DSLContext dsl, UUID usuarioId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "marketing:" + usuarioId);
    }

    /** El telefono, solo si en este momento sigue pudiendose: permiso, canal y baja se vuelven a mirar al mandar. */
    public Optional<String> telefonoSiSigueDeAcuerdo(DSLContext dsl, UUID usuarioId) {
        return dsl.resultQuery(
                        "SELECT x.identificador FROM ({0}) x WHERE x.usuario_id = {1} LIMIT 1",
                        alcanzables(dsl, "TODOS"), DSL.val(usuarioId))
                .fetchOptional(0, String.class);
    }

    /** Avisos comerciales que ya salieron (o estan saliendo) hacia esa persona dentro de la ventana, sin contar este. */
    public int enviadosDesde(DSLContext dsl, UUID usuarioId, UUID menosEste, OffsetDateTime desde) {
        return dsl.resultQuery(
                        """
                        SELECT count(*)::int FROM notificaciones.destinatario_campana
                         WHERE usuario_id = ? AND id <> ? AND intentos > 0
                           AND ((estado = 'ACEPTADO' AND aceptado_en >= ?::timestamptz) OR estado = 'RECLAMADO')
                        """,
                        usuarioId,
                        menosEste,
                        desde)
                .fetchOne(0, int.class);
    }

    public void contarIntento(DSLContext dsl, UUID id) {
        dsl.execute("UPDATE notificaciones.destinatario_campana SET intentos = intentos + 1 WHERE id = ?", id);
    }

    public void aceptado(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE notificaciones.destinatario_campana SET estado = 'ACEPTADO', aceptado_en = ?::timestamptz,
                reservado_hasta = NULL, motivo = NULL WHERE id = ? AND estado = 'RECLAMADO'
                """,
                ahora,
                id);
    }

    /** {@code FALLIDO} u {@code OMITIDO}, con su motivo: no vuelve a intentarse. */
    public void cerrar(DSLContext dsl, UUID id, String estado, String motivo) {
        dsl.execute(
                """
                UPDATE notificaciones.destinatario_campana SET estado = ?, motivo = ?, reservado_hasta = NULL
                WHERE id = ? AND estado = 'RECLAMADO'
                """,
                estado,
                motivo,
                id);
    }

    /** Vuelve a la fila y no se toma antes de {@code noAntesDe}. */
    public void devolver(DSLContext dsl, UUID id, OffsetDateTime noAntesDe) {
        dsl.execute(
                """
                UPDATE notificaciones.destinatario_campana SET estado = 'PENDIENTE', reservado_hasta = ?::timestamptz
                WHERE id = ? AND estado = 'RECLAMADO'
                """,
                noAntesDe,
                id);
    }

    /** El toque, una sola vez y solo de su dueno. {@code false} si ese aviso no es de esa persona. */
    public boolean registrarToque(DSLContext dsl, UUID envioId, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE notificaciones.destinatario_campana SET tocado_en = COALESCE(tocado_en, ?::timestamptz)
                         WHERE id = ? AND usuario_id = ? AND intentos > 0
                        """,
                        ahora,
                        envioId,
                        usuarioId)
                == 1;
    }

    /** La persona hizo lo que la campana buscaba, dentro de la ventana y despues de tocar. Cuenta el ultimo toque. */
    public int registrarConversion(
            DSLContext dsl, UUID usuarioId, String objetivo, OffsetDateTime tocadoDesde, OffsetDateTime cuando) {
        return dsl.execute(
                """
                UPDATE notificaciones.destinatario_campana SET convertido_en = ?::timestamptz
                 WHERE id = (SELECT d.id FROM notificaciones.destinatario_campana d
                               JOIN notificaciones.campana_push c ON c.id = d.campana_id
                              WHERE d.usuario_id = ? AND c.objetivo = ? AND d.convertido_en IS NULL
                                AND d.tocado_en BETWEEN ?::timestamptz AND ?::timestamptz
                              ORDER BY d.tocado_en DESC, d.id LIMIT 1)
                """,
                cuando,
                usuarioId,
                objetivo,
                tocadoDesde,
                cuando);
    }

    public record Conteo(
            int elegidos,
            int intentados,
            int aceptados,
            int fallidos,
            int omitidos,
            int enEspera,
            int tocados,
            int convertidos) {}

    public Conteo contar(DSLContext dsl, UUID campanaId) {
        return dsl.resultQuery(
                        """
                        SELECT count(*)::int, count(*) FILTER (WHERE intentos > 0)::int,
                               count(*) FILTER (WHERE estado = 'ACEPTADO')::int,
                               count(*) FILTER (WHERE estado = 'FALLIDO')::int,
                               count(*) FILTER (WHERE estado = 'OMITIDO')::int,
                               count(*) FILTER (WHERE estado IN ('PENDIENTE', 'RECLAMADO'))::int,
                               count(tocado_en)::int, count(convertido_en)::int
                          FROM notificaciones.destinatario_campana WHERE campana_id = ?
                        """,
                        campanaId)
                .fetchOne(f -> new Conteo(
                        f.get(0, int.class),
                        f.get(1, int.class),
                        f.get(2, int.class),
                        f.get(3, int.class),
                        f.get(4, int.class),
                        f.get(5, int.class),
                        f.get(6, int.class),
                        f.get(7, int.class)));
    }

    /** El consentimiento que publica identidad. Un evento viejo que llega tarde no pisa la decision mas nueva. */
    public boolean aplicarPermiso(
            DSLContext dsl, UUID usuarioId, String canal, boolean otorgado, String version, OffsetDateTime ocurridoEn) {
        return dsl.execute(
                        """
                        INSERT INTO notificaciones.permiso_marketing
                            (id, usuario_id, canal, otorgado, version_texto, ocurrido_en)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?::timestamptz)
                        ON CONFLICT (canal, usuario_id) DO UPDATE
                           SET otorgado = EXCLUDED.otorgado, version_texto = EXCLUDED.version_texto,
                               ocurrido_en = EXCLUDED.ocurrido_en
                         WHERE permiso_marketing.ocurrido_en < EXCLUDED.ocurrido_en
                            -- Dos decisiones con la misma hora: gana el retiro.
                            OR (permiso_marketing.ocurrido_en = EXCLUDED.ocurrido_en AND NOT EXCLUDED.otorgado)
                        """,
                        usuarioId,
                        canal,
                        otorgado,
                        version,
                        ocurridoEn)
                == 1;
    }
}
