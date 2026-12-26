package bo.aportaya.identidad.infraestructura;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** A que correo se puede mandar el codigo de acceso de una cuenta. */
@Component
public class CorreoDeAccesoRepositorio {

    private static final String PROPOSITO = VerificacionCorreoRepositorio.PROPOSITO;

    private final ProteccionDeVerificacionCorreo proteccion;

    private final TokensDeCuentaRepositorio enlaces;

    public CorreoDeAccesoRepositorio(ProteccionDeVerificacionCorreo proteccion, TokensDeCuentaRepositorio enlaces) {
        this.proteccion = proteccion;
        this.enlaces = enlaces;
    }

    /**
     * El correo del usuario, solo si lo confirmo con codigo en el alta.
     *
     * <p>La prueba es el token {@code VERIFICACION_CORREO} consumido y vinculado a la
     * cuenta, con la huella del correo que la cuenta tiene HOY: si el correo cambio
     * despues, el token viejo no lo respalda y no se manda nada. Mandar un codigo de
     * acceso a un correo que nadie confirmo es entregarle la cuenta a quien lo escribio.
     *
     * <p>CU-197: tambien lo prueba haber usado un enlace de invitacion o recuperacion que llego a ese correo.
     *
     * <p>No se usa {@code usuario.correo_verificado_en}: el alta no la completa (hoy esta
     * vacia en todas las cuentas de TEST), y el token es lo que realmente se verifico.
     */
    public Optional<String> correoVerificadoDe(DSLContext dsl, UUID usuarioId) {
        return correoDe(dsl, usuarioId).filter(correo -> confirmado(dsl, usuarioId, correo));
    }

    /**
     * CU-194: a donde mandar el codigo del primer enrolamiento. El verificado o, en el personal interno, el que registro
     * quien lo dio de alta con su segundo factor. Recibir el codigo ahi es la prueba; el de un participante que nadie
     * confirmo lo escribio el mismo y no alcanza.
     */
    public Optional<String> correoParaEnrolar(DSLContext dsl, UUID usuarioId) {
        return correoDe(dsl, usuarioId)
                .filter(correo -> confirmado(dsl, usuarioId, correo)
                        || dsl.fetchExists(dsl.selectOne()
                                .from("identidad.usuario_interno")
                                .where("usuario_id = ?", usuarioId)));
    }

    /** El de la cuenta, confirmado o no: solo para mandarle a su titular el codigo que lo confirma. */
    public Optional<String> correoRegistradoDe(DSLContext dsl, UUID usuarioId) {
        return correoDe(dsl, usuarioId);
    }

    private static Optional<String> correoDe(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional("SELECT correo FROM identidad.usuario WHERE id = ?", usuarioId)
                .map(fila -> fila.get(0, String.class))
                .filter(correo -> !correo.isBlank());
    }

    private boolean confirmado(DSLContext dsl, UUID usuarioId, String correo) {
        return dsl.fetchExists(dsl.selectOne()
                        .from("identidad.token_verificacion")
                        .where(
                                "usuario_id = ? AND proposito = ? AND estado = 'CONSUMIDO' AND firma_hmac = ?",
                                usuarioId,
                                PROPOSITO,
                                proteccion.huellaDestino(correo)))
                || enlaces.pruebaElCorreo(dsl, usuarioId, correo);
    }
}
