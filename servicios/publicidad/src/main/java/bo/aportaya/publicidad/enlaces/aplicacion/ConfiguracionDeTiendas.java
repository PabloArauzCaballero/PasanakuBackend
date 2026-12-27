package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Las fichas de la app en las tiendas (ADR-088). Vacias son validas: mientras la app no este publicada, un enlace que
 * pide la tienda va a su destino en la web.
 */
@Component
public class ConfiguracionDeTiendas {

    private final String android;
    private final String ios;

    public ConfiguracionDeTiendas(
            @Value("${aportaya.enlaces.url-tienda-android:}") String android,
            @Value("${aportaya.enlaces.url-tienda-ios:}") String ios) {
        this.android = validar(android);
        this.ios = validar(ios);
    }

    /** A donde se manda a quien abre: la tienda solo si el enlace la pide, es un telefono y hay ficha. */
    public String destino(String destino, String sinApp, String agente) {
        if (!Enlace.TIENDA.equals(sinApp) || agente == null) {
            return destino;
        }
        if (agente.contains("Android")) {
            return android.isEmpty() ? destino : android;
        }
        if (agente.contains("iPhone") || agente.contains("iPad") || agente.contains("iPod")) {
            return ios.isEmpty() ? destino : ios;
        }
        return destino;
    }

    private static String validar(String url) {
        String limpia = url == null ? "" : url.trim();
        if (!limpia.isEmpty() && !"https".equals(URI.create(limpia).getScheme())) {
            throw new IllegalStateException("ENLACES_URL_TIENDA_* tiene que ser https");
        }
        return limpia;
    }
}
