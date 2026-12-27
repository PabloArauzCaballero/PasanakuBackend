package bo.aportaya.grupos.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Quien ya integra un grupo no entra otra vez por una invitacion: AP-CU69-03, y se le dice solo a esa persona. Integra
 * todo el que no se fue (la misma condicion de {@code uq_participante_vigente_grupo_usuario}): tambien quien debe, esta
 * suspendido o todavia no firmo.
 *
 * <p>Se mira ANTES que los requisitos para entrar: a quien ya esta adentro no le importa que el grupo este lleno.
 */
final class QuienYaIntegra {

    private QuienYaIntegra() {}

    static void rechazar(DSLContext dsl, UUID grupoId, UUID usuarioId) {
        boolean integra = Datos.comoSistema(dsl, () -> dsl.fetchOne(
                        """
                                SELECT EXISTS (SELECT 1 FROM grupos.participante
                                 WHERE grupo_id = ? AND usuario_id = ?
                                   AND estado NOT IN ('RETIRADO','EXPULSADO','REEMPLAZADO'))
                                """,
                        grupoId,
                        usuarioId)
                .get(0, Boolean.class));
        if (integra) throw new ErrorDeNegocio(CodigoError.de(69, 3), "Ya sos participante de este grupo.");
    }
}
