package bo.aportaya.plataforma.web.clientes;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

    private static final Logger BITACORA = LoggerFactory.getLogger(CredencialDeServicioConfigurada.class);

    /**
     * Lo minimo que se espera a que identidad abra la sesion de servicio. Entrar no es una consulta: identidad calcula
     * Argon2id (64 MiB, 3 pasadas), que en TEST llevo entre 0,6 y 1,8 s de procesador por calculo, y el ingreso con exito
     * 3 a 4 s. Con el plazo de las consultas (2 o 3 s) vencia, y crear un grupo salia 422 (2026-12-25). Queda por debajo
     * de los 15 s que espera el gateway.
     */
    static final Duration PLAZO_MINIMO_DE_INGRESO = Duration.ofSeconds(10);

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
        List<String> faltan = Stream.of(
                        telefono.isBlank() ? "TELEFONO" : null,
                        clave.isBlank() ? "CLAVE" : null,
                        semilla.isBlank() ? "TOTP_SEMILLA" : null)
                .filter(Objects::nonNull)
                .map(variable -> prefijoDeVariables + "_SERVICIO_" + variable)
                .toList();
        boolean hayCuenta = faltan.size() < 3;
        if (!hayCuenta && obligatoria) {
            throw new IllegalStateException("El servicio " + servicio
                    + " exige su cuenta de servicio y no arranca sin ella. Faltan: " + String.join(", ", faltan) + ".");
        }
        if (!hayCuenta) {
            if (tokenEmitido.isBlank()) {
                BITACORA.warn(
                        "SIN CUENTA DE SERVICIO: {} arranca, pero todo lo que le pida a otro servicio va a fallar. Faltan: {}.",
                        servicio,
                        String.join(", ", faltan));
            }
            return CredencialDeServicio.fija(tokenEmitido);
        }
        if (!faltan.isEmpty()) {
            throw new IllegalStateException("La cuenta de servicio de " + servicio + " esta a medias. Faltan: "
                    + String.join(", ", faltan) + ".");
        }
        var factor = CredencialPorLogin.totp(semilla.strip());
        Duration plazo = timeout.compareTo(PLAZO_MINIMO_DE_INGRESO) < 0 ? PLAZO_MINIMO_DE_INGRESO : timeout;
        return new CredencialPorLogin(identidad, plazo, servicio, telefono.strip(), clave, factor, Clock.systemUTC());
    }
}
