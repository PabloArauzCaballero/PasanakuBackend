package bo.aportaya.publicidad.enlaces.dominio;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A donde lleva un enlace, ya interpretado y sin ambiguedad (CU-185, R-ENL-02).
 *
 * <p>Se valida sobre las PARTES interpretadas y no sobre el texto: comparar prefijos deja pasar
 * {@code https://aportaya.example@otro.com} o {@code https://aportaya.example.otro.com}. Lo que dos navegadores podrian
 * leer distinto (barra invertida, espacios, caracteres fuera de ASCII) se rechaza en vez de corregirse, y se redirige a
 * la direccion que se valido, no a otra armada despues.
 */
public record DestinoDeEnlace(String url, String anfitrion) {

    public static final int LARGO_MAXIMO = 2048;

    private static final int PUERTO_HTTPS = 443;
    /** Cuantas capas de codificacion se deshacen: un proxy delante de otro puede sacar mas de una. */
    private static final int DECODIFICACIONES = 3;

    private static final Pattern ANFITRION =
            Pattern.compile("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+(?:[a-z]{2,63}|xn--[a-z0-9-]{1,59})");
    private static final Pattern DE_RED_INTERNA =
            Pattern.compile(".*\\.(?:local|localhost|internal|intranet|lan|home|corp|test|invalid|onion|arpa)");

    /** Por que no se admite. Es el codigo que la pantalla traduce al lado del campo. */
    public enum Razon {
        VACIO,
        DEMASIADO_LARGO,
        CARACTER_NO_ADMITIDO,
        NO_ES_HTTPS,
        MAL_FORMADO,
        CON_CREDENCIALES,
        CON_PUERTO,
        DOMINIO_NO_PUBLICO
    }

    /** Un destino rechazado. No repite la direccion: puede llevar datos de alguien en la consulta. */
    public static final class NoAdmitido extends Exception {
        private static final long serialVersionUID = 1L;
        private final Razon razon;

        NoAdmitido(Razon razon) {
            super(razon.name());
            this.razon = razon;
        }

        public Razon razon() {
            return razon;
        }
    }

    public static DestinoDeEnlace de(String texto) throws NoAdmitido {
        if (texto == null || texto.isBlank()) {
            throw new NoAdmitido(Razon.VACIO);
        }
        if (texto.length() > LARGO_MAXIMO) {
            throw new NoAdmitido(Razon.DEMASIADO_LARGO);
        }
        if (texto.chars().anyMatch(c -> c <= ' ' || c > '~' || c == '\\')) {
            throw new NoAdmitido(Razon.CARACTER_NO_ADMITIDO);
        }
        URI uri = interpretar(texto);
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new NoAdmitido(Razon.NO_ES_HTTPS);
        }
        String autoridad = uri.getRawAuthority();
        if (autoridad == null) {
            throw new NoAdmitido(Razon.MAL_FORMADO);
        }
        if (autoridad.indexOf('@') >= 0) {
            throw new NoAdmitido(Razon.CON_CREDENCIALES);
        }
        if (uri.getHost() == null) {
            throw new NoAdmitido(Razon.MAL_FORMADO);
        }
        if (uri.getPort() != -1 && uri.getPort() != PUERTO_HTTPS) {
            throw new NoAdmitido(Razon.CON_PUERTO);
        }
        String anfitrion = uri.getHost().toLowerCase(Locale.ROOT);
        if (!esPublico(anfitrion)) {
            throw new NoAdmitido(Razon.DOMINIO_NO_PUBLICO);
        }
        return new DestinoDeEnlace(armar(anfitrion, uri), anfitrion);
    }

    /**
     * El camino como lo va a entender el servidor que lo reciba: sin codificar, sin barras repetidas y con los puntos ya
     * resueltos. Comparar el texto crudo deja pasar {@code /%65/x}, {@code //e/x} o {@code /a/../e/x}.
     */
    public String caminoNormalizado() {
        String camino = URI.create(url).getRawPath();
        for (int i = 0; i < DECODIFICACIONES && camino.indexOf('%') >= 0; i++) {
            camino = decodificar(camino);
        }
        var partes = new ArrayDeque<String>();
        for (String parte : camino.split("/")) {
            if ("..".equals(parte)) {
                partes.pollLast();
            } else if (!parte.isEmpty() && !".".equals(parte)) {
                partes.addLast(parte);
            }
        }
        return "/" + String.join("/", partes);
    }

    private static String decodificar(String camino) {
        try {
            return URLDecoder.decode(camino.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException codificacionRota) {
            return camino.replace("%", "");
        }
    }

    /** Un nombre de dominio publico: ni una IP, ni una maquina de la red interna. */
    public static boolean esPublico(String anfitrion) {
        return anfitrion.length() <= 253
                && ANFITRION.matcher(anfitrion).matches()
                && !DE_RED_INTERNA.matcher(anfitrion).matches();
    }

    private static URI interpretar(String texto) throws NoAdmitido {
        try {
            return new URI(texto);
        } catch (URISyntaxException ilegible) {
            throw new NoAdmitido(Razon.MAL_FORMADO);
        }
    }

    private static String armar(String anfitrion, URI uri) {
        StringBuilder url = new StringBuilder("https://").append(anfitrion).append(uri.getRawPath());
        if (uri.getRawQuery() != null) {
            url.append('?').append(uri.getRawQuery());
        }
        if (uri.getRawFragment() != null) {
            url.append('#').append(uri.getRawFragment());
        }
        return url.toString();
    }
}
