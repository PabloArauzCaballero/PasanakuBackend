package bo.aportaya.plataforma.web.seguridad;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Supplier;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

/**
 * Le pregunta a {@link GuardiaDePermiso} por una subida antes de recibir sus archivos (condicion 127).
 *
 * <p>La guardia corre dentro de Spring, y un filtro que necesita mirar las partes las hace recibir antes. Aca solo se
 * adelanta la pregunta: el que responde sigue siendo Spring, con su guardia, y esta clase nunca deja pasar nada.
 */
public class PermisoAntesDeRecibir {

    private final Supplier<? extends HandlerMapping> rutas;
    private final GuardiaDePermiso guardia;

    public PermisoAntesDeRecibir(Supplier<? extends HandlerMapping> rutas, GuardiaDePermiso guardia) {
        this.rutas = rutas;
        this.guardia = guardia;
    }

    /** Falso si no hay ruta para ese pedido o la guardia lo rechaza: no vale la pena recibir los archivos. */
    public boolean admite(HttpServletRequest peticion, HttpServletResponse respuesta) {
        // Fuera del try: que falte el mapa de rutas es un error de armado y se tiene que ver, no parecer un rechazo.
        HandlerMapping mapa = rutas.get();
        try {
            if (!ServletRequestPathUtils.hasParsedRequestPath(peticion)) {
                ServletRequestPathUtils.parseAndCache(peticion);
            }
            HandlerExecutionChain ruta = mapa.getHandler(peticion);
            return ruta != null && guardia.preHandle(peticion, respuesta, ruta.getHandler());
        } catch (Exception rechazo) {
            // Spring vuelve a llegar al mismo rechazo y lo responde con el cuerpo de siempre.
            return false;
        }
    }
}
