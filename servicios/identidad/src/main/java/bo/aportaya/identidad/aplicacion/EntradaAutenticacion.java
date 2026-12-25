package bo.aportaya.identidad.aplicacion;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que la pagina traduce desde el cuerpo HTTP. Sin tipos de Spring y sin nada de la
 * capa web: es lo que permite probar el organismo sin levantar un servidor.
 */
public record EntradaAutenticacion(
        /* El telefono E.164 o el correo con el que la persona dice quien es. */
        String identificador,
        char[] credencial,
        String huella,
        String plataforma,
        String ip,
        String agente,
        String trazaId,
        Optional<String> factorPresentado,
        boolean operacionSensible,
        Duration vigenciaDeSesion,
        Optional<String> codigoCorreo) {

    public EntradaAutenticacion(
            String identificador,
            char[] credencial,
            String huella,
            String plataforma,
            String ip,
            String agente,
            String trazaId,
            Optional<String> factorPresentado,
            boolean operacionSensible,
            Duration vigenciaDeSesion) {
        this(
                identificador,
                credencial,
                huella,
                plataforma,
                ip,
                agente,
                trazaId,
                factorPresentado,
                operacionSensible,
                vigenciaDeSesion,
                Optional.empty());
    }

    /** El contrato ya valido el formato: un correo es lo unico que lleva arroba. */
    public boolean esCorreo() {
        return identificador.indexOf('@') >= 0;
    }

    /**
     * Escrito de una sola forma, la misma con la que se busca la cuenta: los intentos se cuentan por lo que se escribio, y un
     * correo en mayusculas es el mismo correo.
     */
    String identificadorQueCuenta() {
        String limpio = identificador.strip();
        return esCorreo() ? limpio.toLowerCase(Locale.ROOT) : limpio;
    }

    /** El «usuario» del contexto mientras todavia no hay usuario autenticado. */
    public static final UUID PROCESO_INGRESO = UUID.fromString("00000000-0000-4000-8000-000000000004");
}
