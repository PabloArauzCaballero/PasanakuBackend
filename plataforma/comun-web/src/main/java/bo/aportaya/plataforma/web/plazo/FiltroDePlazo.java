package bo.aportaya.plataforma.web.plazo;

import bo.aportaya.plataforma.datos.PlazoDelPedido;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.idempotencia.FiltroDeIdempotenciaPersistida;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Condicion 181 · un pedido con {@code Idempotency-Key} termina en su plazo o no confirma nada mas ({@link PlazoDelPedido}).
 *
 * <p>Va adentro del filtro de idempotencia: el plazo rodea la operacion, no el guardado de su respuesta, que de vencerse ahi
 * contestaria un error por algo que se hizo. Lo que ese filtro tardo antes si cuenta: el reloj lo arranca {@link TomaDelPedido}.
 */
public class FiltroDePlazo extends OncePerRequestFilter {

    public static final int ORDEN = FiltroDeIdempotenciaPersistida.ORDEN + 1;

    private static final CodigoError SIN_TERMINAR = CodigoError.de(0, 4);
    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final Duration plazo;
    private final HandlerExceptionResolver errores;

    public FiltroDePlazo(Duration plazo, HandlerExceptionResolver errores) {
        if (!plazo.isPositive()) {
            throw new IllegalArgumentException("aportaya.plazo-del-pedido tiene que ser mayor que cero");
        }
        this.plazo = plazo;
        this.errores = errores;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest peticion) {
        String clave = peticion.getHeader(FiltroDeIdempotenciaPersistida.CABECERA);
        // Una lectura no se retiene: retenerla guardaria en memoria el archivo entero que entrega.
        return clave == null || clave.isBlank() || "GET".equals(peticion.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        boolean sinSaber;
        boolean cayo = false;
        // Se retiene hasta saber: escrita, ya no se puede cambiar por «no sabemos».
        var retenida = new ContentCachingResponseWrapper(respuesta);
        PlazoDelPedido.abrir(TomaDelPedido.de(peticion), plazo);
        try {
            cadena.doFilter(peticion, retenida);
        } catch (IOException | ServletException | RuntimeException fallo) {
            if (!PlazoDelPedido.sinSaber()) {
                throw fallo;
            }
            cayo = true;
        } finally {
            sinSaber = PlazoDelPedido.sinSaber();
            PlazoDelPedido.cerrar();
        }
        // Tambien un 4xx: asi, un rechazo pudo salir de una consulta cortada, y la app suelta la clave con el.
        if (sinSaber && (cayo || retenida.getStatus() >= 400) && !respuesta.isCommitted()) {
            noSeSabe(peticion, retenida);
        }
        retenida.copyBodyToResponse();
    }

    /** No dice que no se hizo: pudo confirmarse una parte. Con la misma clave se sabe. */
    private void noSeSabe(HttpServletRequest peticion, HttpServletResponse respuesta) {
        respuesta.resetBuffer();
        errores.resolveException(
                peticion,
                respuesta,
                null,
                new ServicioNoDisponible(
                        SIN_TERMINAR,
                        "Todavia no sabemos como termino. Volve a intentar: no se va a repetir.",
                        REINTENTAR_EN_SEGUNDOS));
    }
}
