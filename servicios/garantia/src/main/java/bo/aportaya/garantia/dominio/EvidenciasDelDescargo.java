package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Las referencias que acompañan un descargo: un arreglo JSON. Otra cosa se rechaza antes de llegar a la base. */
public final class EvidenciasDelDescargo {

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    /** Un numero mas largo que esto no es una referencia, y JSONB tampoco lo guarda. */
    private static final int ESCALA_MAXIMA = 100;

    private EvidenciasDelDescargo() {}

    /** AP-CU25-13. */
    public static String legibles(String evidenciasJson) {
        try {
            var leido = JSON.readTree(evidenciasJson);
            if (leido != null && leido.isArray() && guardable(leido)) {
                return evidenciasJson;
            }
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            // Se rechaza abajo, sin repetir lo que se mando.
        }
        throw new ErrorDeNegocio(CodigoError.de(25, 13), "Las evidencias del descargo no se pueden leer.");
    }

    /** Sin caracteres nulos ni «medio emoji» (un sustituto UTF-16 suelto). */
    private static boolean escribible(String texto) {
        return texto.codePoints()
                .noneMatch(c -> c == 0 || (c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE));
    }

    /** Lo que JSONB rechaza aunque sea JSON valido: textos que no se pueden escribir y numeros desmedidos. */
    private static boolean guardable(JsonNode nodo) {
        if (nodo.isTextual()) {
            return escribible(nodo.textValue());
        }
        if (nodo.isNumber()) {
            return Math.abs(nodo.decimalValue().scale()) <= ESCALA_MAXIMA;
        }
        for (var campo : nodo.properties()) {
            if (!escribible(campo.getKey())) {
                return false;
            }
        }
        for (JsonNode hijo : nodo) {
            if (!guardable(hijo)) {
                return false;
            }
        }
        return true;
    }
}
