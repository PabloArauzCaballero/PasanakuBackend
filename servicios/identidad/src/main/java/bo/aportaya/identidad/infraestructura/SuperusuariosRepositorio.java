package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.ASIGNACION_ROL;
import static bo.aportaya.identidad.generado.Tables.ROL;

import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** Las consultas sobre quienes tienen {@code SUPER_ADMIN} (CU-08, condicion 268). Sin logica. */
public class SuperusuariosRepositorio {

    public static final String ROL_DE_SUPERUSUARIO = "SUPER_ADMIN";

    /** La asignacion vigente de {@code SUPER_ADMIN} de esa persona, si la tiene. */
    public Optional<UUID> asignacionVigente(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.select(ASIGNACION_ROL.ID)
                .from(ASIGNACION_ROL)
                .join(ROL)
                .on(ROL.ID.eq(ASIGNACION_ROL.ROL_ID))
                .where(ASIGNACION_ROL.USUARIO_ID.eq(usuarioId))
                .and(ROL.CODIGO.eq(ROL_DE_SUPERUSUARIO))
                .and(ASIGNACION_ROL.REVOCADA_EN.isNull())
                .and(ASIGNACION_ROL.VIGENTE_HASTA.isNull().or(ASIGNACION_ROL.VIGENTE_HASTA.gt(ahora)))
                .fetchOptional(ASIGNACION_ROL.ID);
    }

    /**
     * Cuantas personas, sin contar a {@code sinContar}, pueden entrar hoy como superusuario: cuenta activa, rol vigente y
     * TOTP confirmado, que es lo que exige su ingreso. A quien se invito y nunca activo su segundo factor no se lo cuenta.
     *
     * <p>Lee como el proceso: el resultado es una cantidad y la regla no puede depender de lo que ve quien pregunta.
     */
    public int otrosQuePuedenEntrar(DSLContext dsl, UUID sinContar, OffsetDateTime ahora) {
        return Datos.comoSistema(dsl, () -> dsl.fetchSingle(
                        """
                        SELECT count(DISTINCT u.id)::int
                          FROM identidad.usuario u
                          JOIN identidad.asignacion_rol a ON a.usuario_id = u.id
                          JOIN identidad.rol r ON r.id = a.rol_id
                         WHERE u.estado = 'ACTIVO' AND u.id <> ? AND r.codigo = ?
                           AND a.revocada_en IS NULL AND a.otorgada_en <= ?::timestamptz
                           AND (a.vigente_hasta IS NULL OR a.vigente_hasta > ?::timestamptz)
                           AND EXISTS (SELECT 1 FROM identidad.factor_mfa f
                                        WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.activo
                                          AND f.confirmado_en IS NOT NULL)
                        """,
                        sinContar,
                        ROL_DE_SUPERUSUARIO,
                        ahora,
                        ahora)
                .get(0, Integer.class));
    }
}
