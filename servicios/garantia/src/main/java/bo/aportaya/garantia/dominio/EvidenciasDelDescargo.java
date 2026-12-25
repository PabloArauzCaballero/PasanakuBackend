package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Las referencias que acompañan un descargo: un arreglo JSON. Otra cosa se rechaza antes de llegar a la base. */
public final class EvidenciasDelDescargo {

    private static final ObjectMapper JSON = new ObjectMapper();

    private EvidenciasDelDescargo() {}

    /** AP-CU25-13. */
    public static String legibles(String evidenciasJson) {
        try {
            var leido = JSON.readTree(evidenciasJson);
            if (leido != null && leido.isArray()) {
                return evidenciasJson;
            }
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            // Se rechaza abajo, sin repetir lo que se mando.
        }
        throw new ErrorDeNegocio(CodigoError.de(25, 13), "Las evidencias del descargo no se pueden leer.");
    }
}
