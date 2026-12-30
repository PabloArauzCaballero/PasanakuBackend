package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * La cuenta que pasa de revision a activa, y las que quedaron en revision. La precondicion va en la escritura: solo una
 * cuenta {@code PENDIENTE_VERIFICACION} se activa; una suspendida, bloqueada o de baja no.
 */
@Repository
public class CuentasPorActivarRepositorio {

    public boolean activar(DSLContext dsl, UUID usuarioId, String nivelKyc) {
        return dsl.execute(
                        """
                        UPDATE identidad.usuario
                           SET estado = 'ACTIVO', nivel_kyc = ?
                         WHERE id = ? AND estado = 'PENDIENTE_VERIFICACION'
                        """,
                        nivelKyc,
                        usuarioId)
                == 1;
    }

    /** Una cuenta que ya opera sube de nivel; nunca baja, y una bloqueada o dada de baja no se toca. */
    public boolean subirNivel(DSLContext dsl, UUID usuarioId, String nivelKyc) {
        return dsl.execute(
                        """
                        UPDATE identidad.usuario
                           SET nivel_kyc = ?
                         WHERE id = ? AND estado = 'ACTIVO'
                           AND array_position(ARRAY['NINGUNO','BASICO','INTERMEDIO','COMPLETO'], nivel_kyc::text)
                             < array_position(ARRAY['NINGUNO','BASICO','INTERMEDIO','COMPLETO'], ?::text)
                        """,
                        nivelKyc,
                        usuarioId,
                        nivelKyc)
                == 1;
    }

    /** Lo mismo, y ademas sin una medida de seguridad en curso (CU-134): mientras alguien la decide, no se toca. */
    public boolean activarSinMedida(DSLContext dsl, UUID usuarioId, String nivelKyc) {
        return dsl.execute(
                        """
                        UPDATE identidad.usuario u
                           SET estado = 'ACTIVO', nivel_kyc = ?
                         WHERE u.id = ? AND u.estado = 'PENDIENTE_VERIFICACION'
                           AND NOT EXISTS (SELECT 1 FROM identidad.expediente_medida_cuenta m
                                            WHERE m.usuario_id = u.id
                                              AND m.estado NOT IN ('CUMPLIDA', 'DESESTIMADA', 'PRESCRITO', 'REVOCADA'))
                        """,
                        nivelKyc,
                        usuarioId)
                == 1;
    }

    /** El rol base, con quien aprobo como otorgante. */
    public void hacerParticipante(DSLContext dsl, UUID usuarioId, UUID otorgante) {
        dsl.execute(
                """
                INSERT INTO identidad.asignacion_rol
                  (usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en)
                SELECT ?, r.id, 'GLOBAL', NULL, ?, now()
                  FROM identidad.rol r
                 WHERE r.codigo = 'PARTICIPANTE'
                ON CONFLICT DO NOTHING
                """,
                usuarioId,
                otorgante);
    }

    /** Una pagina de cuentas en revision y sin medida en curso, por id; {@code despuesDe} es el ultimo id de la anterior. */
    public List<UUID> enRevision(DSLContext dsl, UUID despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT u.id FROM identidad.usuario u
                         WHERE u.estado = 'PENDIENTE_VERIFICACION' AND u.id > ?
                           AND NOT EXISTS (SELECT 1 FROM identidad.expediente_medida_cuenta m
                                            WHERE m.usuario_id = u.id
                                              AND m.estado NOT IN ('CUMPLIDA', 'DESESTIMADA', 'PRESCRITO', 'REVOCADA'))
                         ORDER BY u.id LIMIT ?
                        """,
                        despuesDe,
                        limite)
                .map(f -> f.get(0, UUID.class));
    }

    /** El rastro de cada cuenta puesta al dia: que verificacion lo respalda, sin datos de la persona. */
    public void anotarPuestaAlDia(
            DSLContext dsl,
            UUID usuarioId,
            UUID verificacionId,
            String nivelKyc,
            UUID correlacion,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_rol, origen, correlation_id, valor_anterior, valor_nuevo,
                     campos_modificados, motivo, fecha_hora)
                VALUES (?, 'usuario', ?, 'CAMBIO_ESTADO', 'sistema', 'TAREA_PROGRAMADA', ?,
                        jsonb_build_object('estado', 'PENDIENTE_VERIFICACION'),
                        jsonb_build_object('estado', 'ACTIVO', 'nivelKyc', ?::text, 'verificacionId', ?::text),
                        'estado,nivel_kyc', 'Puesta al dia: kyc la confirma aprobada y vigente hoy', ?::timestamptz)
                """,
                UUID.randomUUID(),
                usuarioId,
                correlacion,
                nivelKyc,
                verificacionId.toString(),
                ahora);
    }
}
