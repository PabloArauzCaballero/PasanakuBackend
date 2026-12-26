package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.web.client.RestClientResponseException;

/**
 * Que dice un 4xx de nucleo sobre una retencion. Un rechazo definitivo es una lista CERRADA de codigos: cierra la compra o
 * deja el pago para una persona. Todo lo demas (401, 403, 408, 409, 429, un cuerpo ilegible, un codigo que no se conoce) no
 * dice nada de ESA operacion, que pudo haberse hecho en un intento anterior: se vuelve a preguntar con la misma clave.
 */
final class RechazoDeNucleo {

    private static final ObjectMapper JSON = new ObjectMapper();

    /**
     * Los demas codigos de CU-13 se arreglan del otro lado y la misma operacion sale bien: la comision mal cargada o sin
     * respuesta (06, 11), una cuenta de sistema (07), el permiso de este servicio (09).
     */
    private static final Map<String, Resultado> DEFINITIVOS = Map.of(
            "AP-CU13-01", Resultado.SALDO_INSUFICIENTE,
            "AP-CU13-02", Resultado.RECHAZADA,
            "AP-CU13-03", Resultado.YA_CERRADA,
            "AP-CU13-04", Resultado.RECHAZADA,
            "AP-CU13-05", Resultado.RECHAZADA,
            "AP-CU13-08", Resultado.RECHAZADA,
            "AP-CU13-10", Resultado.RECHAZADA,
            "AP-CU13-12", Resultado.SIN_CONFIRMACION,
            "AP-CU13-13", Resultado.CONFIRMACION_INVALIDA);

    private RechazoDeNucleo() {}

    static Resultado clasificar(RestClientResponseException respondio) {
        int estado = respondio.getStatusCode().value();
        // La credencial, la espera y la clave en curso o con otra huella: el codigo del cuerpo no cambia eso.
        if (estado == 401 || estado == 408 || estado == 409 || estado == 429) {
            return Resultado.NO_DISPONIBLE;
        }
        return DEFINITIVOS.getOrDefault(codigoEn(respondio), Resultado.NO_DISPONIBLE);
    }

    /** Para Operaciones: el codigo del contrato, o el estado si no vino. Nunca el mensaje. */
    static String codigoDe(RestClientResponseException respondio) {
        String codigo = codigoEn(respondio);
        return codigo.matches("AP-[A-Z0-9]{2,8}-[0-9]{2}")
                ? codigo
                : "HTTP_" + respondio.getStatusCode().value();
    }

    private static String codigoEn(RestClientResponseException respondio) {
        try {
            return JSON.readTree(respondio.getResponseBodyAsString())
                    .path("codigo")
                    .asText("");
        } catch (Exception ilegible) {
            return "";
        }
    }
}
