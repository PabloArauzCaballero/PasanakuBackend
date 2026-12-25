package bo.aportaya.identidad.aplicacion;

import static bo.aportaya.identidad.generado.Tables.SESION;

import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Triple factor on every issuing path, not only on login.
 *
 * <p>Permissions are computed when a token is signed (ADR-024), so a session that was opened with two factors and
 * whose holder is granted SUPER_ADMIN afterwards would keep renewing SUPER_ADMIN tokens for its whole lifetime without
 * ever proving password, email code and TOTP as SUPER_ADMIN. Such a session is revoked on refresh and no token is
 * signed on it; the holder signs in again through {@link CU04Autenticar}, which demands the three factors.
 */
final class ElevacionASuperAdmin {

    static final String MOTIVO = "TRIPLE_FACTOR_REQUERIDO";

    private final UsuarioRepositorio usuarios;

    ElevacionASuperAdmin(UsuarioRepositorio usuarios) {
        this.usuarios = usuarios;
    }

    /** True when the session predates the SUPER_ADMIN assignment in force: it never carried the three factors. */
    boolean sinTripleFactor(DSLContext dsl, UUID usuario, UUID sesion) {
        return usuarios.superAdminOtorgadoTrasIniciar(dsl, usuario, sesion);
    }

    /** Revokes the session when it never carried the three factors; the revocation commits with the rejection. */
    boolean revocarSiFalta(DSLContext dsl, UUID usuario, UUID sesion, OffsetDateTime ahora) {
        if (!sinTripleFactor(dsl, usuario, sesion)) {
            return false;
        }
        dsl.update(SESION)
                .set(SESION.REVOCADA_EN, ahora)
                .set(SESION.MOTIVO_REVOCACION, MOTIVO)
                .where(SESION.ID.eq(sesion).and(SESION.REVOCADA_EN.isNull()))
                .execute();
        return true;
    }
}
