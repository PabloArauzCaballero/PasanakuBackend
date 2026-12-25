package bo.aportaya.auditoria.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * CU-189 · La recepcion de errores es publica: un cuerpo grande se corta por su largo declarado, antes de leerlo. Sin
 * largo declarado tampoco entra; los navegadores y la app siempre lo mandan.
 */
@Component
class TopeDeCuerpoDeErrores extends OncePerRequestFilter {

    private static final String RUTA = "/plataforma/errores-de-cliente";

    private final long bytesPorEnvio;

    TopeDeCuerpoDeErrores(@Value("${auditoria.errores-de-cliente.bytes-por-envio}") long bytesPorEnvio) {
        this.bytesPorEnvio = bytesPorEnvio;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest pedido) {
        return !"POST".equals(pedido.getMethod()) || !pedido.getRequestURI().endsWith(RUTA);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        long largo = pedido.getContentLengthLong();
        if (largo < 0 || largo > bytesPorEnvio) {
            respuesta.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            return;
        }
        cadena.doFilter(pedido, respuesta);
    }
}
