package bo.aportaya.identidad.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Desde donde llega la peticion en curso: va al rastro de lectura (regla 90.2.7) y al freno del ingreso, nunca al log. */
final class OrigenDeLaPeticion {

    /** Solo un literal: con un nombre, {@link InetAddress#getByName} saldria a preguntarle al DNS. */
    private static final Pattern LITERAL = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}|[0-9a-fA-F:.]*:[0-9a-fA-F:.]*");

    private OrigenDeLaPeticion() {}

    static String ip() {
        return ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getRemoteAddr();
    }

    /**
     * La IP de la persona y no la del gateway. {@code X-Real-IP} lo escribe Kong en cada pedido, pisando el que traiga el cliente;
     * se cree solo si quien se conecto esta en la red interna. Llegando directo desde afuera, vale la de la conexion.
     */
    static String real(HttpServletRequest peticion) {
        String directa = Optional.ofNullable(peticion.getRemoteAddr()).orElse("0.0.0.0");
        String declarada = peticion.getHeader("X-Real-IP");
        return declarada != null && direccion(declarada).isPresent() && interna(directa) ? declarada : directa;
    }

    private static boolean interna(String ip) {
        return direccion(ip)
                .filter(d -> d.isLoopbackAddress() || d.isSiteLocalAddress())
                .isPresent();
    }

    private static Optional<InetAddress> direccion(String ip) {
        if (ip.length() > 45 || !LITERAL.matcher(ip).matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(InetAddress.getByName(ip));
        } catch (UnknownHostException noEsUna) {
            return Optional.empty();
        }
    }
}
