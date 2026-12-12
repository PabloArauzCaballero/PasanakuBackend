package bo.aportaya.plataforma.web.clientes;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;

/**
 * Elige de donde sale la credencial de servicio de un servicio que le habla a otro sin una persona detras. Por orden:
 *
 * <ol>
 *   <li>cuenta de servicio en identidad (telefono, clave y semilla TOTP): se renueva sola ({@link CredencialPorLogin});
 *   <li>un token ya emitido: vive minutos, sirve para una prueba manual;
 *   <li>nada: las operaciones que mueven plata fallan cerradas.
 * </ol>
 *
 * Una configuracion A MEDIAS (telefono sin clave, o sin factor) es un error de arranque: no se degrada en silencio a
 * "sin credencial" (regla 90.3.4). Cada servicio le pasa los nombres de SUS variables para que el mensaje diga cual falta.
 */
public final class CredencialDeServicioConfigurada {

    private CredencialDeServicioConfigurada() {}

    /**
     * @param servicio quien la pide («inversiones», «entregas»)
     * @param prefijoDeVariables el prefijo de sus variables de entorno, en mayusculas («INVERSIONES», «ENTREGAS»)
     */
    public static CredencialDeServicio de(
            String servicio,
            String prefijoDeVariables,
            URI identidad,
            Duration timeout,
            String tokenEmitido,
            String telefono,
            String clave,
            String semilla) {
        return de(servicio, prefijoDeVariables, identidad, timeout, tokenEmitido, telefono, clave, semilla, false);
    }

    /**
     * F1.L2.M14: como {@link #de(String, String, URI, Duration, String, String, String, String)}, pero con
     * {@code obligatoria} el servicio NO ARRANCA sin la cuenta de servicio completa (un token suelto vive minutos y no
     * cuenta): es lo que se enciende en TEST y produccion con {@code aportaya.servicios.credencial-obligatoria=true}.
     */
    public static CredencialDeServicio de(
            String servicio,
            String prefijoDeVariables,
            URI identidad,
            Duration timeout,
            String tokenEmitido,
            String telefono,
            String clave,
            String semilla,
            boolean obligatoria) {
        boolean hayCuenta = !telefono.isBlank() || !clave.isBlank() || !semilla.isBlank();
        if (!hayCuenta && obligatoria) {
            throw new IllegalStateException("El servicio " + servicio + " exige su cuenta de servicio: faltan "
                    + prefijoDeVariables + "_SERVICIO_TELEFONO, " + prefijoDeVariables + "_SERVICIO_CLAVE y "
                    + prefijoDeVariables + "_SERVICIO_TOTP_SEMILLA (aportaya.servicios.credencial-obligatoria=true).");
        }
        if (!hayCuenta) {
            return CredencialDeServicio.fija(tokenEmitido);
        }
        if (telefono.isBlank() || clave.isBlank() || semilla.isBlank()) {
            throw new IllegalStateException("La cuenta de servicio de " + servicio + " esta a medias: hacen falta "
                    + prefijoDeVariables + "_SERVICIO_TELEFONO, " + prefijoDeVariables + "_SERVICIO_CLAVE y un segundo"
                    + " factor " + prefijoDeVariables + "_SERVICIO_TOTP_SEMILLA.");
        }
        var factor = CredencialPorLogin.totp(semilla.strip());
        return new CredencialPorLogin(identidad, timeout, servicio, telefono.strip(), clave, factor, Clock.systemUTC());
    }
}
