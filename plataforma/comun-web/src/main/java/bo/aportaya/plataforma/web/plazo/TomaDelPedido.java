package bo.aportaya.plataforma.web.plazo;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

/** Anota cuando el servidor tomo el pedido, antes que cualquier otro filtro: desde ahi corre el {@link FiltroDePlazo}. */
public class TomaDelPedido extends OncePerRequestFilter {

    public static final int ORDEN = Ordered.HIGHEST_PRECEDENCE;

    private static final String TOMADO = TomaDelPedido.class.getName();

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        peticion.setAttribute(TOMADO, System.nanoTime());
        cadena.doFilter(peticion, respuesta);
    }

    static long de(HttpServletRequest peticion) {
        return peticion.getAttribute(TOMADO) instanceof Long desde ? desde : System.nanoTime();
    }
}
