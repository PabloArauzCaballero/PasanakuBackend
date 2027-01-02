package bo.aportaya.identidad.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * ADR-100 · la pasarela de WhatsApp es software de terceros y solo se la llama: nunca llama ella. Comparte una red con
 * identidad, y desde una red interna se cree el {@code X-Real-IP}; por eso todo pedido que venga de ella se rechaza.
 */
@Component
public class FiltroDeLaPasarela extends OncePerRequestFilter {

    private final Optional<String> anfitrion;
    private final Function<String, InetAddress[]> resolver;

    @Autowired
    public FiltroDeLaPasarela(@Value("${aportaya.identidad.whatsapp.url:}") String url) {
        this(url, FiltroDeLaPasarela::direcciones);
    }

    FiltroDeLaPasarela(String url, Function<String, InetAddress[]> resolver) {
        this.anfitrion = url.isBlank()
                ? Optional.empty()
                : Optional.ofNullable(URI.create(url).getHost());
        this.resolver = resolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        if (vieneDeLaPasarela(pedido.getRemoteAddr())) {
            respuesta.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        cadena.doFilter(pedido, respuesta);
    }

    private boolean vieneDeLaPasarela(String conexion) {
        return anfitrion
                .map(nombre -> Arrays.stream(resolver.apply(nombre))
                        .anyMatch(d -> d.getHostAddress().equals(conexion)))
                .orElse(false);
    }

    /** La maquina virtual guarda la respuesta unos segundos; si no resuelve, no hay pasarela que pueda llamar. */
    private static InetAddress[] direcciones(String nombre) {
        try {
            return InetAddress.getAllByName(nombre);
        } catch (UnknownHostException noEsta) {
            return new InetAddress[0];
        }
    }
}
