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
 * {@code destinatario_campana}, y {@code permiso_marketing} para elegir a quien. Las dos llevan politica de fila por persona: se usan solo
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
    public List<Reservado> reservar(DSLContext dsl, int cuantos, OffsetDateTime ahora, OffsetDateTime hasta) {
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
                        RETURNING d.id, d.usuario_id
                        """,
                        hasta,
                        ahora,
                        cuantos)
                .fetch(f -> new Reservado(f.get(0, UUID.class), f.get(1, UUID.class)));
    }

    public record Reservado(UUID id, UUID usuarioId) {}

    /** {@code enCamino}: quedo en manos del proveedor y nadie anoto que contesto (el proceso murio en el medio). */
    public record Envio(
            UUID id,
            UUID campanaId,
            UUID usuarioId,
            String estadoDeLaCampana,
            String titulo,
            String cuerpo,
            String ruta,
            int intentos,
            boolean enCamino) {}

    /** El envio reclamado por ESTE lote (misma marca), bloqueado; vacio si otra replica lo retomo. */
    public Optional<Envio> reclamado(DSLContext dsl, UUID id, OffsetDateTime marca) {
        return dsl.resultQuery(
                        """
                        SELECT d.id, d.campana_id, d.usuario_id, c.estado, c.titulo, c.cuerpo, c.ruta, d.intentos,
                               d.motivo IS NOT DISTINCT FROM 'EN_CAMINO'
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
                        f.get(7, Integer.class),
                        f.get(8, Boolean.class)));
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

    /**
     * Avisos comerciales que salieron o PUDIERON salir hacia esa persona dentro de la ventana, sin contar este. No mira el
     * estado: el proveedor que entrega y no contesta tambien le sono en el telefono.
     */
    public int enviadosDesde(DSLContext dsl, UUID usuarioId, UUID menosEste, OffsetDateTime desde) {
        return dsl.resultQuery(
                        """
                        SELECT count(*)::int FROM notificaciones.destinatario_campana
                         WHERE usuario_id = ? AND id <> ? AND contado_en >= ?::timestamptz
                        """,
                        usuarioId,
                        menosEste,
                        desde)
                .fetchOne(0, int.class);
    }

    /** Antes de llamar al proveedor: cuenta el intento y ocupa el cupo de la persona. */
    public void contarIntento(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE notificaciones.destinatario_campana
                   SET intentos = intentos + 1, contado_en = ?::timestamptz, motivo = 'EN_CAMINO'
                 WHERE id = ?
                """,
                ahora,
                id);
    }

    /** Seguro que no salio: libera el cupo, salvo que un intento anterior haya quedado en duda. */
    public void noSalio(DSLContext dsl, UUID id) {
        dsl.execute(
                "UPDATE notificaciones.destinatario_campana SET contado_en = NULL WHERE id = ? AND intentos = 1", id);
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

    /** Vuelve a la fila sin haberse intentado. No borra la marca «en camino»: si la tenia, se resuelve en la proxima vuelta. */
    public void esperar(DSLContext dsl, UUID id, OffsetDateTime noAntesDe) {
        dsl.execute(
                """
                UPDATE notificaciones.destinatario_campana SET estado = 'PENDIENTE', reservado_hasta = ?::timestamptz
                WHERE id = ? AND estado = 'RECLAMADO'
                """,
                noAntesDe,
                id);
    }

    /** Despues de un intento que no salio: vuelve a la fila y no se toma antes de {@code noAntesDe}. */
    public void devolver(DSLContext dsl, UUID id, OffsetDateTime noAntesDe) {
        dsl.execute(
                """
                UPDATE notificaciones.destinatario_campana SET estado = 'PENDIENTE', reservado_hasta = ?::timestamptz,
                motivo = NULL WHERE id = ? AND estado = 'RECLAMADO'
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
            int sinConfirmar,
            int omitidos,
            int enEspera,
            int tocados,
            int convertidos) {}

    public Conteo contar(DSLContext dsl, UUID campanaId) {
        return dsl.resultQuery(
                        """
                        SELECT count(*)::int, count(*) FILTER (WHERE intentos > 0)::int,
                               count(*) FILTER (WHERE estado = 'ACEPTADO')::int,
                               count(*) FILTER (WHERE estado = 'FALLIDO' AND motivo IS DISTINCT FROM 'SIN_CONFIRMAR')::int,
                               count(*) FILTER (WHERE estado = 'FALLIDO' AND motivo = 'SIN_CONFIRMAR')::int,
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
                        f.get(7, int.class),
                        f.get(8, int.class)));
    }
}
