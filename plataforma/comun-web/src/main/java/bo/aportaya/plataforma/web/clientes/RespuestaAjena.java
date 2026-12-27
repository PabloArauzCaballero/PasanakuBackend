package bo.aportaya.plataforma.web.clientes;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.traza.Traza;
import com.fasterxml.jackson.databind.JsonMappingException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientResponseException;

/**
 * Lo que contesta otro servicio se queda de este lado (condicion 183, regla 90.2.1 y 90.1.13).
 *
 * <p>Su cuerpo es texto que no controlamos: puede traer datos de una persona. A quien pregunta le sale un 503 con un
 * texto fijo; a la bitacora, a quien se llamo, el estado, la traza y su codigo, y este solo si tiene la forma de los
 * nuestros. Ni el mensaje ni la excepcion se registran: el mensaje de {@link RestClientResponseException} copia el cuerpo.
 */
final class RespuestaAjena {

    /** Infraestructura, no un caso de uso, como {@code AP-CU00-01} y {@code AP-CU00-02}. */
    static final CodigoError CODIGO = CodigoError.de(0, 3);

    static final int REINTENTAR_EN_SEGUNDOS = 30;

    private static final String MENSAJE =
            "No pudimos completar la operacion porque una parte del sistema no respondio. Volve a intentar en un momento.";

    private static final Logger BITACORA = LoggerFactory.getLogger(RespuestaAjena.class);

    private static final int LO_QUE_SE_MIRA = 2_000;
    private static final Pattern CODIGO_PROPIO =
            Pattern.compile("\"codigo\"\\s*:\\s*\"(AP-[A-Z]{2,4}[0-9]{0,3}-[0-9]{2})\"");

    private static final Pattern NOMBRE_DE_CAMPO = Pattern.compile("[a-zA-Z]{1,40}|\\[]");

    private RespuestaAjena() {}

    /** El dependido fallo: queda registrado y sale el error para quien pregunto. */
    static ServicioNoDisponible fallo(String destino, RestClientResponseException respondio) {
        registrar(destino, respondio);
        return new ServicioNoDisponible(CODIGO, MENSAJE, REINTENTAR_EN_SEGUNDOS);
    }

    /**
     * Contesto bien pero con algo que no se entiende (HTML, JSON roto, otro tipo). El mensaje del lector copia un trozo de lo
     * recibido, y sin traducirlo viajaria a la cola muerta en las cabeceras de un consumidor. Se anota que clase de fallo fue
     * y en que campo, nunca el mensaje ni el valor.
     */
    static ServicioNoDisponible ilegible(String destino, Throwable falla) {
        Throwable causa = falla;
        while (causa.getCause() != null && !(causa instanceof JsonMappingException)) {
            causa = causa.getCause();
        }
        BITACORA.warn(
                "el servicio {} contesto algo ilegible causa={} campo={} trazaId={}",
                destino,
                causa.getClass().getSimpleName(),
                campoDe(causa),
                Traza.actual());
        return new ServicioNoDisponible(CODIGO, MENSAJE, REINTENTAR_EN_SEGUNDOS);
    }

    private static String campoDe(Throwable causa) {
        if (!(causa instanceof JsonMappingException json) || json.getPath().isEmpty()) {
            return "ninguno";
        }
        return json.getPath().stream()
                .map(paso -> paso.getFieldName() == null ? "[]" : paso.getFieldName())
                // Un mapa puede traer un dato como nombre de campo.
                .map(nombre -> NOMBRE_DE_CAMPO.matcher(nombre).matches() ? nombre : "?")
                .collect(Collectors.joining("."));
    }

    static void registrar(String destino, RestClientResponseException respondio) {
        BITACORA.warn(
                "el servicio {} respondio {} codigo={} trazaId={}",
                destino,
                respondio.getStatusCode().value(),
                codigoDe(respondio.getResponseBodyAsString()),
                Traza.actual());
    }

    /** Red caida o tiempo agotado: la clase del fallo alcanza; su mensaje trae la direccion llamada. */
    static void registrarSinRespuesta(String destino, Throwable fallo) {
        Throwable causa = fallo.getCause() == null ? fallo : fallo.getCause();
        BITACORA.warn(
                "el servicio {} no respondio causa={} trazaId={}",
                destino,
                causa.getClass().getSimpleName(),
                Traza.actual());
    }

    static String codigoDe(String cuerpo) {
        if (cuerpo == null) {
            return "ninguno";
        }
        Matcher m = CODIGO_PROPIO.matcher(cuerpo.substring(0, Math.min(cuerpo.length(), LO_QUE_SE_MIRA)));
        return m.find() ? m.group(1) : "ninguno";
    }
}
