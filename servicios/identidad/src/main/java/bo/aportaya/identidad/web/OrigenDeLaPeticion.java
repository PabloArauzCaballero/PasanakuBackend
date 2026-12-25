package bo.aportaya.identidad.web;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Desde donde llega la peticion en curso: va al rastro de lectura (regla 90.2.7), nunca al log. */
final class OrigenDeLaPeticion {

    private OrigenDeLaPeticion() {}

    private static final java.util.regex.Pattern DIRECCION =
            java.util.regex.Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}|(?=.*:)[0-9a-fA-F:.]{2,45}");

    /**
     * La direccion de quien pide y no la del gateway: Kong la calcula ({@code KONG_REAL_IP_HEADER}, solo desde sus redes de
     * confianza) y la reescribe siempre en {@code X-Real-IP}, asi que el cliente no la elige. Sin gateway, la de la conexion.
     */
    static String real(jakarta.servlet.http.HttpServletRequest peticion) {
        String declarada = peticion.getHeader("X-Real-IP");
        if (declarada != null && DIRECCION.matcher(declarada).matches()) {
            try {
                // Ya es una direccion escrita: getByName no consulta a nadie.
                return java.net.InetAddress.getByName(declarada).getHostAddress();
            } catch (java.net.UnknownHostException noEsDireccion) {
                return deLaConexion(peticion);
            }
        }
        return deLaConexion(peticion);
    }

    private static String deLaConexion(jakarta.servlet.http.HttpServletRequest peticion) {
        return java.util.Optional.ofNullable(peticion.getRemoteAddr()).orElse("0.0.0.0");
    }

    static String ip() {
        return ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getRemoteAddr();
    }
}
