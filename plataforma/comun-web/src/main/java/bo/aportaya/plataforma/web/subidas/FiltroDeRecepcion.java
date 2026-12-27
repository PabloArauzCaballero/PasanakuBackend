package bo.aportaya.plataforma.web.subidas;

import bo.aportaya.plataforma.dominio.CupoDeMemoria;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.idempotencia.FiltroDeIdempotenciaPersistida;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Cuantos pedidos con archivos se atienden a la vez (condicion 127). El servidor guarda lo recibido antes de que corra el
 * caso de uso, asi que el lugar se toma ANTES de leer el cuerpo y se devuelve al terminar el pedido. El que no entra recibe
 * 503 en el momento, sin ocupar nada: quien reintenta es el cliente.
 */
public class FiltroDeRecepcion extends OncePerRequestFilter {

    /** Despues de la cadena de seguridad y antes del filtro de idempotencia, que ya mira las partes. */
    public static final int ORDEN = FiltroDeIdempotenciaPersistida.ORDEN - 1;

    private final CupoDeMemoria recibiendo;
    private final long pedidoMaximo;
    private final HandlerExceptionResolver errores;

    public FiltroDeRecepcion(CupoDeMemoria recibiendo, long pedidoMaximo, HandlerExceptionResolver errores) {
        this.recibiendo = recibiendo;
        this.pedidoMaximo = pedidoMaximo;
        this.errores = errores;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest peticion) {
        String tipo = peticion.getContentType();
        return tipo == null || !tipo.toLowerCase(Locale.ROOT).startsWith("multipart/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        CupoDeMemoria.Lugar lugar;
        try {
            lugar = recibiendo.tomar(aRecibir(peticion.getContentLengthLong()));
        } catch (ServicioNoDisponible sinLugar) {
            if (errores.resolveException(peticion, respuesta, null, sinLugar) == null) {
                throw sinLugar;
            }
            return;
        }
        try (lugar) {
            cadena.doFilter(peticion, respuesta);
        }
    }

    /** Lo que declara; si no lo dice, o dice mas de lo que se admite, el maximo: nunca se recibe mas que eso. */
    private long aRecibir(long declarado) {
        return declarado < 0 ? pedidoMaximo : Math.min(declarado, pedidoMaximo);
    }
}
