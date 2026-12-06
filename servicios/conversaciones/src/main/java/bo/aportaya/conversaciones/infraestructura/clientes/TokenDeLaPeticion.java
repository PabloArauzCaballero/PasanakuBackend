package bo.aportaya.conversaciones.infraestructura.clientes;

import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * El token de acceso de la persona de la peticion en curso (cabecera {@code Authorization: Bearer}), para llamar a
 * publicidad en su nombre. Vacio si no hay peticion (por ejemplo, desde un trabajo): la llamada falla cerrada. El token
 * nunca se registra (regla 90.2.9). La cabecera ya la valido la guardia de seguridad antes de llegar a la ruta.
 */
public final class TokenDeLaPeticion implements Supplier<Optional<String>> {

    private static final String PREFIJO = "Bearer ";

    @Override
    public Optional<String> get() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos)) {
            return Optional.empty();
        }
        String cabecera = atributos.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
        if (cabecera == null || !cabecera.regionMatches(true, 0, PREFIJO, 0, PREFIJO.length())) {
            return Optional.empty();
        }
        String token = cabecera.substring(PREFIJO.length()).strip();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }
}
