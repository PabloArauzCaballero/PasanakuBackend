package bo.aportaya.notificaciones.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El canal {@code CORREO} de una persona en {@code notificaciones.canal_vinculado}: de ahi lee CU-80 a que casilla
 * escribir. Un solo canal activo por persona, porque CU-80 lo lee con {@code fetchOne}. Corre como sistema.
 */
@Component
public class CanalCorreoRepositorio {

    /** Siempre en el mismo orden (correo y despues persona), para que dos transacciones no se esperen en cruz. */
    public void bloquear(DSLContext dsl, UUID usuarioId, String correo) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "canal-correo:" + correo);
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "canal-correo-usuario:" + usuarioId);
    }

    /** ¿Ya se registro algo mas nuevo para esta persona? Un mensaje atrasado no puede revivir la casilla vieja. */
    public boolean hayAlgoMasNuevo(DSLContext dsl, UUID usuarioId, OffsetDateTime vigenteDesde) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM notificaciones.canal_vinculado
                        WHERE usuario_id = ? AND tipo = 'CORREO' AND verificado_en > ?::timestamptz)
                        """,
                        usuarioId,
                        vigenteDesde)
                .get(0, Boolean.class);
    }

    /** ¿La persona pidio no recibir correos? Eso sobrevive a un cambio de casilla. */
    public boolean bloqueadoPorLaPersona(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM notificaciones.canal_vinculado
                        WHERE usuario_id = ? AND tipo = 'CORREO' AND estado = 'BLOQUEADO_POR_USUARIO')
                        """,
                        usuarioId)
                .get(0, Boolean.class);
    }

    /** Las demas casillas de la persona dejan de estar verificadas y de ser canal. */
    public int retirar(DSLContext dsl, UUID usuarioId, String salvo, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE notificaciones.canal_vinculado SET verificado = false, verificado_en = ?::timestamptz,
                  estado = CASE WHEN estado = 'BLOQUEADO_POR_USUARIO' THEN estado ELSE 'DADO_DE_BAJA' END
                WHERE usuario_id = ? AND tipo = 'CORREO' AND identificador <> ? AND verificado
                """,
                ahora,
                usuarioId,
                salvo);
    }

    /**
     * Deja la casilla como canal verificado de la persona. Si era de otra cuenta, pasa a esta: identidad es quien sabe de
     * quien es un correo confirmado. El consentimiento de la otra persona no se hereda.
     */
    public void vincular(DSLContext dsl, UUID usuarioId, String correo, boolean bloqueado, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO notificaciones.canal_vinculado
                  (usuario_id, tipo, identificador, verificado, verificado_en, rebotes_consecutivos, estado)
                VALUES (?, 'CORREO', ?, true, ?::timestamptz, 0, ?)
                ON CONFLICT (tipo, identificador) DO UPDATE SET usuario_id = EXCLUDED.usuario_id, verificado = true,
                  verificado_en = EXCLUDED.verificado_en, rebotes_consecutivos = 0, estado = EXCLUDED.estado,
                  opt_out_en = CASE WHEN canal_vinculado.usuario_id = EXCLUDED.usuario_id THEN canal_vinculado.opt_out_en END,
                  motivo_opt_out = CASE WHEN canal_vinculado.usuario_id = EXCLUDED.usuario_id
                    THEN canal_vinculado.motivo_opt_out END
                """,
                usuarioId,
                correo,
                ahora,
                bloqueado ? "BLOQUEADO_POR_USUARIO" : "ACTIVO");
    }
}
