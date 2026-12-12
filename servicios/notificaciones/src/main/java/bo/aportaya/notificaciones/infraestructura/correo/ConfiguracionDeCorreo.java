package bo.aportaya.notificaciones.infraestructura.correo;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.infraestructura.simulado.MensajeriaSimulada;
import bo.aportaya.plataforma.datos.Datos;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Which e-mail provider is connected (L4, 2026-12-12). {@code aportaya.notificaciones.correo.proveedor}:
 * <ul>
 *   <li>{@code simulado} (default): nothing leaves the network; the {@code CORREO_GMAIL_API} catalog row stays out of
 *       routing ({@code ProveedorRepositorio}).
 *   <li>{@code gmail_api}: the Gmail API adapter, and the {@code CORREO_GMAIL_API} row enabled for routing. Its four
 *       credentials are MANDATORY and arrive only from the environment ({@code GMAIL_CLIENT_ID},
 *       {@code GMAIL_CLIENT_SECRET}, {@code GMAIL_REFRESH_TOKEN}, {@code GMAIL_FROM_EMAIL}); a missing one stops the
 *       service at startup and the message names the variable, never its value (rule 90.3.4).
 * </ul>
 * Anything else stops the service: a typo must not silently fall back to the simulator.
 */
@Configuration
public class ConfiguracionDeCorreo {

    public static final String PROPIEDAD = "aportaya.notificaciones.correo.proveedor";
    public static final String GMAIL = "gmail_api";
    public static final String SIMULADO = "simulado";

    /** The Gmail client for {@code proveedor}, or empty with the simulator. Fails on unknown values or missing keys. */
    static Optional<CorreoPorGmail> correoPorGmail(Environment entorno, String proveedor, Duration tiempoMaximo) {
        String elegido = proveedor == null ? "" : proveedor.trim();
        if (SIMULADO.equals(elegido)) {
            return Optional.empty();
        }
        if (!GMAIL.equals(elegido)) {
            throw new IllegalStateException(
                    PROPIEDAD + " (NOTIFICACIONES_CORREO_PROVEEDOR) debe ser " + SIMULADO + " o " + GMAIL);
        }
        return Optional.of(new CorreoPorGmail(
                entorno.getProperty("aportaya.notificaciones.correo.gmail.url-api", "https://gmail.googleapis.com"),
                entorno.getProperty(
                        "aportaya.notificaciones.correo.gmail.url-oauth", "https://oauth2.googleapis.com/token"),
                exigir(entorno, "client-id", "GMAIL_CLIENT_ID"),
                exigir(entorno, "client-secret", "GMAIL_CLIENT_SECRET"),
                exigir(entorno, "refresh-token", "GMAIL_REFRESH_TOKEN"),
                exigir(entorno, "from-email", "GMAIL_FROM_EMAIL"),
                tiempoMaximo,
                Clock.systemUTC()));
    }

    @Bean
    public ContenidoDelEnvio contenidoDelEnvio(Datos datos, PlatformTransactionManager transacciones) {
        return new ContenidoDelEnvio(datos, transacciones);
    }

    /** The adapter behind the push router: CORREO by Gmail when connected, the rest by the simulator. */
    @Bean
    public EnrutadorDeCorreo enrutadorDeCorreo(
            MensajeriaSimulada otrosCanales,
            ContenidoDelEnvio contenidos,
            Environment entorno,
            @Value("${" + PROPIEDAD + ":" + SIMULADO + "}") String proveedor,
            @Value("${aportaya.notificaciones.correo.tiempo-maximo:PT5S}") Duration tiempoMaximo) {
        return new EnrutadorDeCorreo(otrosCanales, correoPorGmail(entorno, proveedor, tiempoMaximo), contenidos);
    }

    private static String exigir(Environment entorno, String clave, String variable) {
        String valor = entorno.getProperty("aportaya.notificaciones.correo.gmail." + clave);
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException(variable + " es obligatoria con " + PROPIEDAD + "=" + GMAIL);
        }
        return valor.trim();
    }
}
