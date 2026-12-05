package bo.aportaya.identidad.socios.infraestructura;

import java.util.Arrays;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * MKT Ola 2 (CU-145): a donde apunta el enlace de la invitacion del socio ({@code aportaya.acceso.url-portal-socios},
 * en TEST {@code PORTAL_SOCIOS_URL}).
 *
 * <p>Se valida <b>al arrancar</b> (regla 90.3.4): con la URL vacia fuera del perfil {@code local}, identidad no
 * arranca. Si arrancara, toda invitacion de socio saldria con un enlace roto y nadie lo notaria hasta que un socio
 * reclame. No es un secreto: es configuracion obligatoria.
 */
@Component
public class UrlDelPortalDeSocios {

    static final String PROPIEDAD = "aportaya.acceso.url-portal-socios";
    private static final String LOCAL = "local";

    private final String url;

    // Dos constructores: sin @Autowired, Spring busca uno sin argumentos y el contexto no levanta.
    @Autowired
    public UrlDelPortalDeSocios(Environment entorno, @Value("${" + PROPIEDAD + ":}") String url) {
        this(entorno.getActiveProfiles(), url);
    }

    UrlDelPortalDeSocios(String[] perfilesActivos, String url) {
        String limpia = url == null ? "" : url.trim();
        boolean vacia = limpia.isEmpty();
        if (vacia && !soloLocal(perfilesActivos)) {
            throw new IllegalStateException(PROPIEDAD + " (PORTAL_SOCIOS_URL) es obligatoria fuera del perfil local:"
                    + " sin ella la invitacion del socio sale con un enlace roto. Fail closed (regla 90.3.4).");
        }
        if (!vacia && !(limpia.startsWith("https://") || limpia.startsWith("http://"))) {
            throw new IllegalStateException(PROPIEDAD + " (PORTAL_SOCIOS_URL) tiene que ser una URL http(s) absoluta.");
        }
        this.url = limpia;
    }

    public String valor() {
        if (url.isEmpty()) {
            throw new IllegalStateException(PROPIEDAD + " no esta configurada (perfil local sin portal de socios).");
        }
        return url;
    }

    /** {@code true} solo si hay al menos un perfil activo y todos son {@code local}. */
    static boolean soloLocal(String[] activos) {
        return activos != null
                && activos.length > 0
                && Arrays.stream(activos)
                        .map(p -> p.trim().toLowerCase(Locale.ROOT))
                        .allMatch(LOCAL::equals);
    }
}
