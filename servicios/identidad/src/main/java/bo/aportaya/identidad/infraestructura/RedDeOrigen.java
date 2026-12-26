package bo.aportaya.identidad.infraestructura;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.regex.Pattern;

/** La red de una IP: la direccion entera en IPv4 y el /64 en IPv6. */
final class RedDeOrigen {

    /** Solo un literal: con un nombre, {@link InetAddress#getByName} saldria a preguntarle al DNS. */
    private static final Pattern LITERAL = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}|[0-9a-fA-F:.]*:[0-9a-fA-F:.]*");

    private static final int BYTES_DEL_PREFIJO = 8;

    private RedDeOrigen() {}

    static String de(String ip) {
        if (!LITERAL.matcher(ip).matches()) {
            return "desconocida";
        }
        try {
            InetAddress direccion = InetAddress.getByName(ip);
            return direccion instanceof Inet6Address
                    ? HexFormat.of().formatHex(Arrays.copyOf(direccion.getAddress(), BYTES_DEL_PREFIJO)) + "/64"
                    : direccion.getHostAddress();
        } catch (UnknownHostException noEsUna) {
            return "desconocida";
        }
    }
}
