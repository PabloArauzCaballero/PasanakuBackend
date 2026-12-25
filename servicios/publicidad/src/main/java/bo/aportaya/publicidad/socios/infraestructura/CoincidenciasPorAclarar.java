package bo.aportaya.publicidad.socios.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * {@code coincidencia_por_aclarar} (R-PUB-35, condicion 168): cumplimiento confirmo una coincidencia y aca no hay un control
 * que la respalde. Frena al negocio sin fabricar ese control, y deja de frenar cuando el control aparece o cuando otra
 * persona de cumplimiento la libera.
 */
final class CoincidenciasPorAclarar {

    /** Una por cribado: si ya se aclaro, el aviso repetido no la vuelve a abrir. */
    int marcar(DSLContext dsl, UUID socioId, UUID cribadoId, UUID confirmadaPor, OffsetDateTime ahora) {
        return dsl.execute(
                """
                INSERT INTO publicidad.coincidencia_por_aclarar
                    (socio_comercial_id, cribado_id, estado, confirmada_por, recibida_en)
                SELECT s.id, ?::uuid, 'ABIERTA', ?::uuid, ?::timestamptz
                  FROM publicidad.socio_comercial s WHERE s.id = ?::uuid
                ON CONFLICT DO NOTHING
                """,
                cribadoId,
                confirmadaPor,
                ahora,
                socioId);
    }

    boolean existe(DSLContext dsl, UUID cribadoId) {
        return dsl.fetchExists(
                dsl.selectOne().from("publicidad.coincidencia_por_aclarar").where("cribado_id = ?::uuid", cribadoId));
    }

    /** El control aparecio confirmado: ahora frena el. Si una persona ya habia liberado la marca, el control nace liberado. */
    void trasladar(DSLContext dsl, UUID cribadoId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.coincidencia_por_aclarar SET estado = 'TRASLADADA', aclarada_en = ?::timestamptz
                 WHERE cribado_id = ?::uuid AND estado = 'ABIERTA'
                   AND EXISTS (SELECT 1 FROM publicidad.cribado_de_socio c
                                WHERE c.cribado_id = ?::uuid AND c.resultado = 'CONFIRMADA')
                """,
                ahora,
                cribadoId,
                cribadoId);
        dsl.execute(
                """
                UPDATE publicidad.cribado_de_socio c SET liberado_por = m.aclarada_por, liberado_en = m.aclarada_en
                  FROM publicidad.coincidencia_por_aclarar m
                 WHERE m.cribado_id = c.cribado_id AND c.cribado_id = ?::uuid AND m.estado = 'LIBERADA'
                   AND c.resultado = 'CONFIRMADA' AND c.liberado_en IS NULL
                """,
                cribadoId);
    }

    /** El control aparecio y no es: solo si se pidio despues de recibir la confirmacion. Uno de antes no la desmiente. */
    void descartar(DSLContext dsl, UUID cribadoId, OffsetDateTime pedidoEn, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.coincidencia_por_aclarar SET estado = 'DESCARTADA', aclarada_en = ?::timestamptz
                 WHERE cribado_id = ?::uuid AND estado = 'ABIERTA' AND recibida_en < ?::timestamptz
                """,
                ahora,
                cribadoId,
                pedidoEn);
    }

    int liberar(DSLContext dsl, UUID socioId, UUID cribadoId, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.coincidencia_por_aclarar
                   SET estado = 'LIBERADA', aclarada_por = ?::uuid, aclarada_en = ?::timestamptz
                 WHERE cribado_id = ?::uuid AND socio_comercial_id = ?::uuid AND estado = 'ABIERTA'
                """,
                quien,
                ahora,
                cribadoId,
                socioId);
    }
}
