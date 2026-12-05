package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.aplicacion.RespuestaDeResena;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * ADAPTADOR TRANSITORIO DECLARADO (brecha L1-B6, regla 65) del organismo de respuesta de CU-141 de la Ola 1, que no
 * esta en esta rama. Cumple su contrato en la base: una sola respuesta por reseña con la precondicion EN LA ESCRITURA
 * ({@code respuesta_socio IS NULL}), quien/cuando y la clave de la respuesta (CHECK {@code ck_resena_compra_respuesta},
 * UNIQUE {@code uq_resena_compra_clave_respuesta}). La misma clave es la misma respuesta (reintento); otra clave sobre
 * una reseña ya respondida, YA_RESPONDIDA. El filtro de contacto lo hace el caso de uso antes (422 AP-CU141-03). Al
 * mergear el organismo de CU-141 se reemplaza por el suyo sin tocar CU-150.
 */
@Component
public class RespuestaDeResenaTransitoria implements RespuestaDeResena {

    @Override
    public Desenlace responder(DSLContext dsl, UUID socioId, UUID resenaId, String texto, UUID quien, String clave) {
        int n = dsl.execute(
                """
                UPDATE publicidad.resena_compra
                   SET respuesta_socio = ?, respondida_por = ?::uuid, respondida_en = now(), clave_respuesta = ?,
                       actualizada_en = now()
                 WHERE id = ?::uuid AND socio_comercial_id = ?::uuid AND respuesta_socio IS NULL
                   AND estado_moderacion <> 'OCULTA'
                """,
                texto,
                quien,
                clave,
                resenaId,
                socioId);
        if (n == 1) {
            return Desenlace.RESPONDIDA;
        }
        var previa = dsl.fetchOptional(
                """
                SELECT clave_respuesta FROM publicidad.resena_compra
                 WHERE id = ?::uuid AND socio_comercial_id = ?::uuid AND estado_moderacion <> 'OCULTA'
                """,
                resenaId,
                socioId);
        if (previa.isEmpty()) {
            return Desenlace.NO_EXISTE;
        }
        return clave.equals(previa.get().get(0, String.class)) ? Desenlace.RESPONDIDA : Desenlace.YA_RESPONDIDA;
    }
}
