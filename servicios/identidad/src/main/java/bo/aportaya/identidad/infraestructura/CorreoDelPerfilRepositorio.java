package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * CU-09 §6 · el correo agregado o cambiado desde el perfil. Sin columna nueva: el codigo que lo confirma lleva en su clave
 * de idempotencia que salio del perfil y de que cuenta ({@code perfil:<usuario>:<pedido>}).
 */
@Repository
public class CorreoDelPerfilRepositorio {

    private static final String MARCA = "perfil:";

    public static String clave(UUID usuario, UUID pedido) {
        return MARCA + usuario + ":" + pedido;
    }

    /** Codigos que esta persona pidio desde su perfil, sin contar el reintento del pedido actual. */
    public int pedidosDesde(DSLContext dsl, UUID usuario, String claveActual, OffsetDateTime desde) {
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM identidad.token_verificacion WHERE proposito = ?\
                         AND clave_idempotencia LIKE ? AND clave_idempotencia <> ? AND emitido_en > ?::timestamptz""",
                        VerificacionCorreoRepositorio.PROPOSITO,
                        MARCA + usuario + ":%",
                        claveActual,
                        desde)
                .get(0, Integer.class);
    }

    /** Un codigo del alta, o pedido por otra cuenta, no sirve para cambiar este correo: no paso por la clave. */
    public boolean esDeEstaCuenta(DSLContext dsl, UUID verificacion, UUID usuario) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.token_verificacion")
                .where(
                        "id = ? AND proposito = ? AND clave_idempotencia LIKE ?",
                        verificacion,
                        VerificacionCorreoRepositorio.PROPOSITO,
                        MARCA + usuario + ":%"));
    }

    /** Cuando se confirmo el ultimo cambio: durante el plazo no se firman actos con plata. */
    public Optional<OffsetDateTime> ultimoCambioDesde(DSLContext dsl, UUID usuario, OffsetDateTime desde) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT max(consumido_en) AS cuando FROM identidad.token_verificacion WHERE usuario_id = ?\
                         AND proposito = ? AND estado = 'CONSUMIDO' AND clave_idempotencia LIKE ?\
                         AND consumido_en > ?::timestamptz""",
                        usuario,
                        VerificacionCorreoRepositorio.PROPOSITO,
                        MARCA + "%",
                        desde)
                .get("cuando", OffsetDateTime.class));
    }

    public void guardar(DSLContext dsl, UUID usuario, String correo) {
        dsl.execute("UPDATE identidad.usuario SET correo = ? WHERE id = ?", correo, usuario);
    }

    /** Un codigo de clave olvidada que salio a la casilla de antes deja de servir. */
    public void anularCodigosDeClave(DSLContext dsl, UUID usuario, OffsetDateTime ahora) {
        dsl.execute(
                """
                        UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,\
                         motivo_invalidacion = 'Cambio de correo' WHERE usuario_id = ? AND proposito = ?\
                         AND estado IN ('EMITIDO', 'ENVIADO')""",
                ahora,
                usuario,
                ClaveOlvidadaRepositorio.PROPOSITO);
    }
}
