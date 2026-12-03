package bo.aportaya.identidad.web;

import bo.aportaya.identidad.web.generado.modelo.EntradaDesafioDeStepUp;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.module.SimpleModule;
import java.io.IOException;
import org.springframework.stereotype.Component;

/**
 * REV-13 B2 · El {@code monto} del step-up v2 viaja como CADENA decimal (contrato {@code EntradaDesafioDeStepUp}, regla
 * 91.1.1). Jackson, por omision, convierte un numero JSON ({@code 6000.00}) a la cadena {@code "6000.00"} y el patron
 * lo deja pasar: un cliente que manda numeros funcionaria por accidente con unos montos y no con otros. Este modulo
 * exige el token de cadena SOLO para ese campo (mixin sobre el modelo generado, que no se edita a mano); un numero
 * responde 400 por el manejador global, como cualquier JSON que no respeta el contrato.
 */
@Component
public class ModuloDeMontoEstricto extends SimpleModule {

    public ModuloDeMontoEstricto() {
        super("identidad-monto-estricto");
        setMixInAnnotation(EntradaDesafioDeStepUp.class, MontoSoloCadena.class);
    }

    /** Mixin: el setter de {@code monto} se deserializa con {@link CadenaEstricta}. */
    abstract static class MontoSoloCadena {
        @JsonDeserialize(using = CadenaEstricta.class)
        abstract void setMonto(String monto);
    }

    /** Acepta solo {@code VALUE_STRING}; un numero, booleano u objeto es una entrada que no cumple el contrato. */
    static final class CadenaEstricta extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_STRING) {
                return p.getText();
            }
            return (String) ctxt.handleUnexpectedToken(String.class, p);
        }
    }
}
