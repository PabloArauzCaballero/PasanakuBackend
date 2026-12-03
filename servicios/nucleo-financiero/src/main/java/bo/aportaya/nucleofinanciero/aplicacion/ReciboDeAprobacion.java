package bo.aportaya.nucleofinanciero.aplicacion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.UUID;

/**
 * El recibo guardado de la segunda firma de un retiro (H2.S3): lo que devuelve el reintento con la misma
 * {@code Idempotency-Key} sin volver a transicionar ni pedir otra evidencia. Separado de {@link ResolucionDeRetiro}
 * (EJEC10, barrido de 300 lineas).
 */
final class ReciboDeAprobacion {

    private static final ObjectMapper JSON = new ObjectMapper();

    private ReciboDeAprobacion() {}

    static String escribir(CU11RetirarSaldo.SalidaAprobacion salida) {
        return JSON.createObjectNode()
                .put("ordenRetiroId", salida.ordenRetiroId().toString())
                .put("estado", salida.estado())
                .put("aprobadaPor", salida.aprobadaPor().toString())
                .toString();
    }

    static CU11RetirarSaldo.SalidaAprobacion leer(String guardado) {
        try {
            JsonNode nodo = JSON.readTree(guardado);
            return new CU11RetirarSaldo.SalidaAprobacion(
                    UUID.fromString(nodo.path("ordenRetiroId").asText()),
                    nodo.path("estado").asText(),
                    UUID.fromString(nodo.path("aprobadaPor").asText()));
        } catch (IOException | IllegalArgumentException ilegible) {
            throw new IllegalStateException("El recibo guardado de la aprobacion no se puede leer", ilegible);
        }
    }
}
