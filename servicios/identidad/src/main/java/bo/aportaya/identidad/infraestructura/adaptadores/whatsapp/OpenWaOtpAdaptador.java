package bo.aportaya.identidad.infraestructura.adaptadores.whatsapp;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * OpenWA-OTP por la red interna ({@code /api/v1/send-otp} y {@code /api/v1/verify-otp}, ADR-100).
 *
 * <p>Usa su propio cliente HTTP, no el global: a un programa de terceros no le llega el token de nadie. El telefono y el
 * codigo viajan solo en el cuerpo, y de una falla se registra nada mas que el estado HTTP: el cuerpo de la pasarela
 * repite el numero.
 */
public final class OpenWaOtpAdaptador implements CodigoPorWhatsApp {

    private static final Logger BITACORA = LoggerFactory.getLogger(OpenWaOtpAdaptador.class);
    private static final Duration CONEXION = Duration.ofSeconds(1);

    private final ClienteConCircuito cliente;
    private final String clave;

    public OpenWaOtpAdaptador(String url, String clave, Duration espera, ConfiguracionDeCircuito circuito) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(CONEXION);
        fabrica.setReadTimeout(espera);
        this.cliente = new ClienteConCircuito(RestClient.builder().requestFactory(fabrica), url, "openwa", circuito);
        this.clave = clave;
    }

    @Override
    public boolean habilitado() {
        return true;
    }

    @Override
    public Envio enviar(String telefonoE164) {
        try {
            Map<?, ?> cuerpo = pedir("/api/v1/send-otp", Map.of("phone", telefonoE164));
            if (cuerpo == null || !Boolean.TRUE.equals(cuerpo.get("ok"))) {
                return Envio.noDisponible();
            }
            return Envio.enviado(numero(cuerpo.get("expiresIn")));
        } catch (RestClientResponseException respondio) {
            int estado = respondio.getStatusCode().value();
            if (estado == 429) {
                return Envio.esperar(espera(respondio));
            }
            if (estado == 400 && respondio.getResponseBodyAsString().contains("not registered on WhatsApp")) {
                return Envio.sinWhatsApp();
            }
            BITACORA.warn("la pasarela de WhatsApp rechazo un envio: HTTP {}", estado);
            return Envio.noDisponible();
        } catch (RestClientException caida) {
            BITACORA.warn("la pasarela de WhatsApp no respondio al envio");
            return seQuedoEsperando(caida) ? Envio.incierto() : Envio.noDisponible();
        }
    }

    @Override
    public Comprobacion comprobar(String telefonoE164, String codigo) {
        try {
            Map<?, ?> cuerpo = pedir("/api/v1/verify-otp", Map.of("phone", telefonoE164, "otp", codigo));
            return cuerpo != null && Boolean.TRUE.equals(cuerpo.get("verified"))
                    ? Comprobacion.CORRECTO
                    : Comprobacion.NO_DISPONIBLE;
        } catch (RestClientResponseException respondio) {
            int estado = respondio.getStatusCode().value();
            String texto = respondio.getResponseBodyAsString();
            // Sin `verified` en el cuerpo es el tope de la pasarela (comun a todos), no un juicio sobre este codigo.
            if ((estado == 400 || estado == 429) && texto.contains("\"verified\"")) {
                return texto.contains("Invalid OTP") ? Comprobacion.INCORRECTO : Comprobacion.YA_NO_SIRVE;
            }
            BITACORA.warn("la pasarela de WhatsApp no comprobo un codigo: HTTP {}", estado);
            return Comprobacion.NO_DISPONIBLE;
        } catch (RestClientException caida) {
            BITACORA.warn("la pasarela de WhatsApp no respondio a una comprobacion");
            return Comprobacion.NO_DISPONIBLE;
        }
    }

    /**
     * La pasarela encola y espera entre mensajes: si se acabo el plazo de LECTURA, el pedido ya estaba entregado y el mensaje
     * puede salir despues. Sin conexion o con el circuito abierto no salio nada.
     */
    private static boolean seQuedoEsperando(Throwable falla) {
        for (Throwable causa = falla; causa != null; causa = causa.getCause()) {
            if (causa instanceof SocketTimeoutException lenta) {
                return String.valueOf(lenta.getMessage())
                        .toLowerCase(Locale.ROOT)
                        .contains("read");
            }
        }
        return false;
    }

    private Map<?, ?> pedir(String ruta, Map<String, String> cuerpo) {
        return cliente.ejecutar(rest -> rest.post()
                .uri(ruta)
                .header("x-api-key", clave)
                .body(cuerpo)
                .retrieve()
                .body(Map.class));
    }

    /** El de su cuerpo o, si es el tope general, el de la cabecera; nunca menos de un segundo. */
    private static long espera(RestClientResponseException respondio) {
        var texto = respondio.getResponseBodyAsString();
        var enElCuerpo =
                java.util.regex.Pattern.compile("\"retryAfter\"\\s*:\\s*(\\d+)").matcher(texto);
        if (enElCuerpo.find()) {
            return Math.max(1, Long.parseLong(enElCuerpo.group(1)));
        }
        var cabeceras = respondio.getResponseHeaders();
        String valor = cabeceras == null ? null : cabeceras.getFirst("Retry-After");
        return valor != null && valor.matches("\\d{1,6}") ? Math.max(1, Long.parseLong(valor)) : 60;
    }

    private static long numero(Object valor) {
        return valor instanceof Number n ? n.longValue() : 0;
    }
}
