package bo.aportaya.identidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Como termino el intento. **No es una excepcion, y eso es deliberado.**
 *
 * <p>El intento fallido tiene que quedar registrado: si el caso de uso lanzara para
 * rechazar, la transaccion revertiria y con ella el {@code intento_autenticacion} que
 * acaba de escribir. Los fallidos se perderian, que es exactamente lo contrario de lo
 * que pide el caso de uso — «asi los fallidos tambien quedan».
 *
 * <p>La traduccion a {@code 422} la hace la pagina, despues del {@code COMMIT}.
 */
public record ResultadoDeAutenticacion(
        boolean exitoso,
        Optional<UUID> usuarioId,
        Optional<UUID> sesionId,
        Optional<OffsetDateTime> expiraEn,
        boolean requiereFactorAdicional,
        boolean dispositivoConfiable,
        /**
         * Si quien entra tiene algun rol de ambito GLOBAL.
         *
         * <p>Lo necesita quien emite el token para ponerle el rol que corresponde. Sin
         * esto la sesion de un operador salia con rol de participante, y las politicas
         * de fila —que miran `app.rol`— no le dejaban ver nada que no fuera suyo: el
         * backoffice entero devolvia listas vacias sin un solo error.
         */
        boolean esOperador,
        Optional<CodigoError> codigo,
        String mensaje,
        /** CU-194: presente solo cuando lo unico que se puede hacer es enrolar el primer autenticador. */
        Optional<PermisoDeEnrolamiento> enrolamiento,
        /** Presente solo cuando el codigo no salio porque falta esperar: desde cuando se puede pedir otro. */
        Optional<Instant> desde) {

    public ResultadoDeAutenticacion(
            boolean exitoso,
            Optional<UUID> usuarioId,
            Optional<UUID> sesionId,
            Optional<OffsetDateTime> expiraEn,
            boolean requiereFactorAdicional,
            boolean dispositivoConfiable,
            boolean esOperador,
            Optional<CodigoError> codigo,
            String mensaje) {
        this(
                exitoso,
                usuarioId,
                sesionId,
                expiraEn,
                requiereFactorAdicional,
                dispositivoConfiable,
                esOperador,
                codigo,
                mensaje,
                Optional.empty(),
                Optional.empty());
    }

    /** AP-CU04-14: el operador todavia no tiene autenticador y el codigo para activarlo ya salio a su correo. */
    public static ResultadoDeAutenticacion enrolamientoPendiente() {
        return new ResultadoDeAutenticacion(
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                true,
                false,
                false,
                Optional.of(CodigoError.de(4, 14)),
                "Te enviamos un codigo a tu correo. Escribilo para activar tu autenticador.");
    }

    /** CU-194: sin sesion y sin titular a la vista: de aca no puede salir un token de acceso. */
    public static ResultadoDeAutenticacion puedeEnrolar(PermisoDeEnrolamiento permiso) {
        return new ResultadoDeAutenticacion(
                true,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                true,
                false,
                false,
                Optional.empty(),
                "",
                Optional.of(permiso),
                Optional.empty());
    }

    /**
     * De quien es la sesion, ademas de cual.
     *
     * <p>El titular viaja en el resultado porque el token de acceso se emite a su nombre
     * (ADR-024) y quien lo emite no puede volver a preguntarle a la base quien acaba de
     * entrar: preguntar dos veces abre la ventana para que las dos respuestas difieran.
     */
    public static ResultadoDeAutenticacion sesionAbierta(
            UUID usuarioId, UUID sesionId, OffsetDateTime expiraEn, boolean dispositivoConfiable, boolean esOperador) {
        return new ResultadoDeAutenticacion(
                true,
                Optional.of(usuarioId),
                Optional.of(sesionId),
                Optional.of(expiraEn),
                false,
                dispositivoConfiable,
                esOperador,
                Optional.empty(),
                "");
    }

    public static ResultadoDeAutenticacion faltaSegundoFactor(boolean dispositivoConfiable) {
        return new ResultadoDeAutenticacion(
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                true,
                dispositivoConfiable,
                false,
                Optional.of(CodigoError.de(4, 3)),
                "Confirma el codigo que te enviamos para terminar de entrar.");
    }

    /** CU-04 §2a: el mismo codigo de siempre, sin decir si la clave estaba bien ni si algo salio por correo. */
    public static ResultadoDeAutenticacion hacenFaltaClaveYCodigo() {
        return new ResultadoDeAutenticacion(
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                true,
                false,
                false,
                Optional.of(CodigoError.de(4, 3)),
                "Para cuidar la cuenta hace falta un codigo: esta en tu app de autenticacion o en el correo confirmado.");
    }

    /** AP-CU04-10: igual que el factor requerido, pero el proveedor ya acepto el correo con el codigo. */
    public static ResultadoDeAutenticacion factorEnviadoPorCorreo(boolean dispositivoConfiable) {
        return new ResultadoDeAutenticacion(
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                true,
                dispositivoConfiable,
                false,
                Optional.of(CodigoError.de(4, 10)),
                "Te enviamos el codigo a tu correo verificado. Escribilo para terminar de entrar.");
    }

    /** El codigo no salio porque falta esperar: el mensaje dice desde cuando, y {@code desde} lo lleva exacto. */
    public static ResultadoDeAutenticacion codigoDesde(CodigoError codigo, String mensaje, Instant desde) {
        return new ResultadoDeAutenticacion(
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                false,
                false,
                false,
                Optional.of(codigo),
                mensaje,
                Optional.empty(),
                Optional.of(desde));
    }

    public static ResultadoDeAutenticacion rechazado(CodigoError codigo, String mensaje) {
        return new ResultadoDeAutenticacion(
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                false,
                false,
                false,
                Optional.of(codigo),
                mensaje);
    }
}
