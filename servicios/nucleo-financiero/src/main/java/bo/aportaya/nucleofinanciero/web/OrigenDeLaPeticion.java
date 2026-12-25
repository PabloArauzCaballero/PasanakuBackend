package bo.aportaya.nucleofinanciero.web;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Desde donde llega la peticion en curso: va al rastro de lectura (regla 90.2.7), nunca al log. */
final class OrigenDeLaPeticion {

    private OrigenDeLaPeticion() {}

    static String ip() {
        return ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getRemoteAddr();
    }
}
