package bo.aportaya.plataforma.web.idempotencia;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.util.Set;

/**
 * El cuerpo que entra en la huella: el pedido sin los campos que solo lo AUTORIZAN. Quien vuelve a confirmar la misma
 * operacion manda otra evidencia de segundo factor, y sigue siendo la misma operacion. Cada servicio declara esos campos,
 * por nombre y del primer nivel ({@code aportaya.idempotencia.campos-que-autorizan}); sin declararlos, la huella es la de
 * los bytes tal cual llegaron.
 */
final class CuerpoQueIdentifica {

    /** Los numeros se conservan como vienen: 1.10 y 1.1 no pasan a ser el mismo pedido. */
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .setNodeFactory(new JsonNodeFactory(true));

    private final Set<String> autorizan;

    CuerpoQueIdentifica(Set<String> autorizan) {
        this.autorizan = Set.copyOf(autorizan);
    }

    byte[] de(byte[] cuerpo) {
        if (autorizan.isEmpty() || cuerpo.length == 0) {
            return cuerpo;
        }
        try {
            if (JSON.readTree(cuerpo) instanceof ObjectNode pedido) {
                // Se escribe siempre de nuevo, traiga o no el campo: con y sin evidencia tienen que coincidir.
                return JSON.writeValueAsBytes(pedido.without(autorizan));
            }
        } catch (IOException noEsJson) {
            return cuerpo;
        }
        return cuerpo;
    }
}
