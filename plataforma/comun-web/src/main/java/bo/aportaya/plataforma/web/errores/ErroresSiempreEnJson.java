package bo.aportaya.plataforma.web.errores;

import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.ExceptionHandlerExceptionResolver;

/**
 * El cuerpo de un error sale siempre en JSON, acepte lo que acepte el cliente.
 *
 * <p>Spring negocia tambien el cuerpo que devuelve un {@code @ExceptionHandler}: si el cliente solo acepta otro formato no
 * puede escribirlo, el manejador falla y una regla de negocio (422) termina en 500. El tipo se fija aca, una vez, y no en
 * cada manejador: vale tambien para los que cada servicio declara y para los que se escriban despues.
 */
@Configuration
public class ErroresSiempreEnJson implements WebMvcConfigurer {

    @Override
    public void extendHandlerExceptionResolvers(List<HandlerExceptionResolver> resolutores) {
        for (HandlerExceptionResolver resolutor : resolutores) {
            if (resolutor instanceof ExceptionHandlerExceptionResolver manejadores) {
                var propios = manejadores.getReturnValueHandlers();
                List<HandlerMethodReturnValueHandler> conTipo = new ArrayList<>();
                conTipo.add(new ConTipoFijo(propios));
                conTipo.addAll(propios.getHandlers());
                manejadores.setReturnValueHandlers(conTipo);
            }
        }
    }

    /** Le pone el tipo al {@link ErrorApi} que no lo trae y se lo pasa al que lo escribe. */
    private record ConTipoFijo(HandlerMethodReturnValueHandler quienEscribe)
            implements HandlerMethodReturnValueHandler {

        @Override
        public boolean supportsReturnType(MethodParameter tipo) {
            return ResponseEntity.class.isAssignableFrom(tipo.getParameterType());
        }

        @Override
        public void handleReturnValue(
                Object valor, MethodParameter tipo, ModelAndViewContainer contenedor, NativeWebRequest pedido)
                throws Exception {
            Object salida = valor;
            if (valor instanceof ResponseEntity<?> respuesta
                    && respuesta.getBody() instanceof ErrorApi error
                    && respuesta.getHeaders().getContentType() == null) {
                HttpHeaders cabeceras = new HttpHeaders();
                cabeceras.addAll(respuesta.getHeaders());
                cabeceras.setContentType(MediaType.APPLICATION_JSON);
                salida = new ResponseEntity<>(error, cabeceras, respuesta.getStatusCode());
            }
            quienEscribe.handleReturnValue(salida, tipo, contenedor, pedido);
        }
    }
}
