package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.aplicacion.RespuestaDeResena;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * ADAPTADOR TRANSITORIO DECLARADO (brecha L1-B6, regla 65) del organismo de respuesta de CU-141 de la Ola 1 (lote L2),
 * que no esta en esta rama. Cumple su contrato en la base: una sola respuesta por reseña con la precondicion EN LA
 * ESCRITURA ({@code respuesta_socio IS NULL}) y quien/cuando (CHECK {@code ck_resena_compra_respuesta}). El filtro de
 * contacto lo hace el caso de uso antes (422 AP-CU141-03). Al mergear L2 se reemplaza por {@code CU141CalificarCompra}.
 */
@Component
public class RespuestaDeResenaTransitoria implements RespuestaDeResena {

    @Override
    public Desenlace responder(DSLContext dsl, UUID socioId, UUID resenaId, String texto, UUID quien) {
        int n = dsl.execute(
                """
                UPDATE publicidad.resena_compra
                   SET respuesta_socio = ?, respondida_por = ?::uuid, respondida_en = now(), actualizada_en = now()
                 WHERE id = ?::uuid AND socio_comercial_id = ?::uuid AND respuesta_socio IS NULL
                   AND estado_moderacion <> 'OCULTA'
                """,
                texto,
                quien,
                resenaId,
                socioId);
        if (n == 1) {
            return Desenlace.RESPONDIDA;
        }
        boolean existe = dsl.fetchExists(dsl.selectOne()
                .from("publicidad.resena_compra")
                .where(
                        "id = ?::uuid AND socio_comercial_id = ?::uuid AND estado_moderacion <> 'OCULTA'",
                        resenaId,
                        socioId));
        return existe ? Desenlace.YA_RESPONDIDA : Desenlace.NO_EXISTE;
    }
}
