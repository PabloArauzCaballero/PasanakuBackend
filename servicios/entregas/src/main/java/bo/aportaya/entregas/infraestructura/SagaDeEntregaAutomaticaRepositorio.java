package bo.aportaya.entregas.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * La saga de la entrega automatica en {@code entregas.estado_saga} (ADR-028), una fila por periodo.
 *
 * <ul>
 *   <li>{@code INICIADA}: hay aviso de recaudo y falta fondear (o falta el turno, o {@code aportes} no respondio).
 *   <li>{@code EN_CURSO}: se fondeo con faltante; espera otro aviso del mismo periodo para completar el MISMO fondeo.
 *   <li>{@code COMPLETADA}: el pozo quedo fondeado completo. Otro aviso ya no hace nada.
 *   <li>{@code FALLIDA}: un rechazo definitivo (el periodo es de otro grupo, el monto ya esta autorizado): pide una persona
 *       ({@link RetomaDeEntregaRepositorio}).
 * </ul>
 *
 * <p>Una {@code INICIADA} que fallo por algo que puede pasar lleva en {@code datos} cuantos {@code intentos} van,
 * {@code espera} (por que), {@code proximoEn} y, si ya la tiene que ver una persona, {@code atascadaDesde}.
 *
 * <p>La unicidad {@code (tipo_saga, clave_negocio)} es la de la base: dos avisos simultaneos del mismo periodo
 * terminan en UNA fila.
 */
@Component
public class SagaDeEntregaAutomaticaRepositorio {

    public static final String TIPO = "entrega-automatica";

    public record Saga(UUID periodoId, UUID grupoId, String estado, String correlationId, int intentos) {}

    /**
     * Registra el aviso: crea la saga o la reabre si estaba esperando otro aviso ({@code EN_CURSO}). Una saga
     * {@code COMPLETADA} o {@code FALLIDA} no se toca.
     */
    public void avisar(DSLContext dsl, UUID periodoId, UUID grupoId, String motivo, UUID correlationId) {
        dsl.execute(
                """
                INSERT INTO entregas.estado_saga (tipo_saga, clave_negocio, paso, estado, datos)
                VALUES (?, ?, 0, 'INICIADA',
                        jsonb_build_object('grupoId', ?::text, 'motivo', ?::text, 'correlationId', ?::text))
                ON CONFLICT (tipo_saga, clave_negocio) DO UPDATE
                   SET estado = 'INICIADA', actualizado_en = now(),
                       datos = excluded.datos
                               || jsonb_strip_nulls(jsonb_build_object('retomas', estado_saga.datos -> 'retomas'))
                 WHERE entregas.estado_saga.estado = 'EN_CURSO'
                """,
                TIPO,
                periodoId.toString(),
                grupoId.toString(),
                motivo,
                correlationId.toString());
    }

    public Optional<Saga> delPeriodo(DSLContext dsl, UUID periodoId) {
        return dsl.resultQuery(
                        """
                        SELECT estado, datos->>'grupoId' AS grupo, datos->>'correlationId' AS correlacion,
                               coalesce((datos->>'intentos')::int, 0) AS intentos
                          FROM entregas.estado_saga
                         WHERE tipo_saga = ? AND clave_negocio = ?
                        """,
                        TIPO,
                        periodoId.toString())
                .fetchOptional(f -> new Saga(
                        periodoId,
                        UUID.fromString(f.get("grupo", String.class)),
                        f.get("estado", String.class),
                        f.get("correlacion", String.class),
                        f.get("intentos", Integer.class)));
    }

    /** Pasa de {@code INICIADA} al estado dado; {@code false} si otro proceso ya la movio. */
    public boolean cerrar(DSLContext dsl, UUID periodoId, String estado, int paso) {
        return dsl.execute(
                        """
                        UPDATE entregas.estado_saga
                           SET estado = ?, paso = ?, actualizado_en = now()
                         WHERE tipo_saga = ? AND clave_negocio = ? AND estado = 'INICIADA'
                        """,
                        estado,
                        paso,
                        TIPO,
                        periodoId.toString())
                == 1;
    }

    /** {@code INICIADA} a {@code FALLIDA}, con el motivo a la vista. */
    public boolean fallar(DSLContext dsl, UUID periodoId, String motivo) {
        return dsl.execute(
                        """
                        UPDATE entregas.estado_saga
                           SET estado = 'FALLIDA', paso = 9, actualizado_en = now(),
                               datos = datos || jsonb_build_object('espera', ?::text, 'fallidaEn', now())
                         WHERE tipo_saga = ? AND clave_negocio = ? AND estado = 'INICIADA'
                        """,
                        motivo,
                        TIPO,
                        periodoId.toString())
                == 1;
    }

    /** Espera algo que se sabe que falta: el barrido no la toma de nuevo enseguida y no cuenta como intento fallido. */
    public void tocar(DSLContext dsl, UUID periodoId) {
        dsl.execute(
                """
                UPDATE entregas.estado_saga
                   SET datos = datos - 'retenida' - 'intentos' - 'espera' - 'proximoEn' - 'atascadaDesde',
                       actualizado_en = now()
                 WHERE tipo_saga = ? AND clave_negocio = ? AND estado = 'INICIADA'
                """,
                TIPO,
                periodoId.toString());
    }

    /** Un intento que fallo por algo que puede pasar: cuando se vuelve a probar y, si ya van muchos, desde cuando se ve. */
    public void reintentar(
            DSLContext dsl, UUID periodoId, int intento, String espera, OffsetDateTime proximoEn, boolean aLaVista) {
        dsl.execute(
                """
                UPDATE entregas.estado_saga
                   SET datos = (datos - 'retenida')
                               || jsonb_build_object('intentos', ?::int, 'espera', ?::text, 'proximoEn', ?::text)
                               || CASE WHEN ? AND NOT jsonb_exists(datos, 'atascadaDesde')
                                       THEN jsonb_build_object('atascadaDesde', now()) ELSE '{}'::jsonb END,
                       actualizado_en = now()
                 WHERE tipo_saga = ? AND clave_negocio = ? AND estado = 'INICIADA'
                """,
                intento,
                espera,
                proximoEn.toString(),
                aLaVista,
                TIPO,
                periodoId.toString());
    }

    /** Las que siguen fallando despues de los intentos en silencio. */
    public int atascadas(DSLContext dsl) {
        return contar(
                dsl,
                """
                SELECT count(*)::int FROM entregas.estado_saga
                 WHERE tipo_saga = ? AND estado = 'INICIADA' AND datos ->> 'atascadaDesde' IS NOT NULL
                """);
    }

    public int fallidas(DSLContext dsl) {
        return contar(
                dsl,
                """
                SELECT count(*)::int FROM entregas.estado_saga
                 WHERE tipo_saga = ? AND estado = 'FALLIDA'
                """);
    }

    /** Sigue {@code INICIADA} y ademas dice por que espera. {@link #cerrar} la saca de la lista. */
    public void retener(DSLContext dsl, UUID periodoId) {
        dsl.execute(
                """
                UPDATE entregas.estado_saga
                   SET datos = datos || '{"retenida": "TURNO_SIN_TITULAR"}'::jsonb, actualizado_en = now()
                 WHERE tipo_saga = ? AND clave_negocio = ? AND estado = 'INICIADA'
                """,
                TIPO,
                periodoId.toString());
    }

    public int retenidas(DSLContext dsl) {
        return contar(
                dsl,
                """
                SELECT count(*)::int FROM entregas.estado_saga
                 WHERE tipo_saga = ? AND estado = 'INICIADA' AND datos ->> 'retenida' IS NOT NULL
                """);
    }

    private static int contar(DSLContext dsl, String consulta) {
        return dsl.fetchOne(consulta, TIPO).get(0, Integer.class);
    }

    /** Las iniciadas que nadie toco desde {@code antesDe} y cuya espera ya paso, de la mas vieja a la mas nueva. */
    public List<UUID> iniciadas(DSLContext dsl, OffsetDateTime antesDe, OffsetDateTime ahora, int limite) {
        return dsl.resultQuery(
                        """
                        SELECT clave_negocio FROM entregas.estado_saga
                         WHERE tipo_saga = ? AND estado = 'INICIADA' AND actualizado_en < CAST(? AS timestamptz)
                           AND coalesce((datos ->> 'proximoEn')::timestamptz, '-infinity') <= CAST(? AS timestamptz)
                         ORDER BY actualizado_en, clave_negocio
                         LIMIT ?
                        """,
                        TIPO,
                        antesDe,
                        ahora,
                        limite)
                .fetch(f -> UUID.fromString(f.get(0, String.class)));
    }
}
