package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.publicidad.enlaces.dominio.DestinoDeEnlace;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Lo que depende del entorno (ADR-088): el dominio de los enlaces y los dominios a los que se puede ir sin que lo apruebe
 * otra persona. Las dos vacias son validas y seguras: sin dominio no hay direccion para compartir ni QR, y sin lista todo
 * destino lo aprueba otra persona. Un valor mal escrito no arranca: un dominio equivocado se descubre impreso.
 */
@Component
public class ConfiguracionDeEnlaces {

    private final String base;
    private final Set<String> permitidos;

    public ConfiguracionDeEnlaces(
            @Value("${aportaya.enlaces.url-base:}") String base,
            @Value("${aportaya.enlaces.dominios-permitidos:}") List<String> permitidos) {
        this.base = validarBase(base == null ? "" : base.trim());
        this.permitidos = permitidos.stream()
                .map(d -> d.trim().toLowerCase(Locale.ROOT))
                .filter(d -> !d.isEmpty())
                .map(ConfiguracionDeEnlaces::validarDominio)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Coincidencia exacta: un subdominio no hereda el permiso, porque puede ser de otro duenio. */
    public boolean permitido(DestinoDeEnlace destino) {
        return permitidos.contains(destino.anfitrion());
    }

    /**
     * Si el destino es otro enlace corto nuestro: seria una cadena, y un enlace a si mismo no termina nunca. En el dominio
     * de los enlaces, por sus dos caminos; en cualquier otro, por el de la API, al que llega todo dominio nuestro. No se
     * cierra el dominio entero porque puede ser el mismo de la app web.
     */
    public boolean esUnEnlaceCorto(DestinoDeEnlace destino) {
        String camino = destino.caminoNormalizado().toLowerCase(Locale.ROOT);
        boolean enElDominio = !base.isEmpty()
                && destino.anfitrion().equals(URI.create(base).getHost())
                && (camino.startsWith("/e/") || camino.startsWith("/q/"));
        return enElDominio || camino.contains("/enlaces/ir/");
    }

    public Optional<String> urlCorta(String codigo) {
        return base.isEmpty() ? Optional.empty() : Optional.of(base + "/e/" + codigo);
    }

    /** Un camino distinto al de compartir: es lo que separa un escaneo de un clic sin seguir a nadie. */
    public Optional<String> urlDelQr(String codigo) {
        return base.isEmpty() ? Optional.empty() : Optional.of(base + "/q/" + codigo);
    }

    private static String validarBase(String texto) {
        if (texto.isEmpty()) {
            return "";
        }
        String limpia = texto.endsWith("/") ? texto.substring(0, texto.length() - 1) : texto;
        URI uri;
        try {
            uri = URI.create(limpia);
        } catch (IllegalArgumentException ilegible) {
            throw new IllegalStateException("ENLACES_URL_BASE no es una direccion valida", ilegible);
        }
        boolean local = "http".equals(uri.getScheme()) && "localhost".equals(uri.getHost());
        boolean soloOrigen = uri.getHost() != null
                && uri.getRawPath().isEmpty()
                && uri.getRawQuery() == null
                && uri.getRawFragment() == null
                && uri.getRawUserInfo() == null;
        if (!soloOrigen || !(local || "https".equals(uri.getScheme()))) {
            throw new IllegalStateException(
                    "ENLACES_URL_BASE tiene que ser https://<dominio>, sin camino (o http://localhost en desarrollo)");
        }
        return limpia.toLowerCase(Locale.ROOT);
    }

    private static String validarDominio(String dominio) {
        if (!DestinoDeEnlace.esPublico(dominio)) {
            throw new IllegalStateException("ENLACES_DOMINIOS_PERMITIDOS: «" + dominio
                    + "» no es un dominio exacto (sin https://, sin camino y sin asterisco)");
        }
        return dominio;
    }
}
