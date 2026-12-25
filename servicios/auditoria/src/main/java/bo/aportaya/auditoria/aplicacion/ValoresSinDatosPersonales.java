package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Locale;

/**
 * Los valores anterior y nuevo de la bitacora, sin datos de contacto, documentos ni cuentas. La fila guardada no se toca
 * (es inmutable y esta encadenada): se tapa al leerla, y lo nuevo se tapa antes de escribirlo.
 */
public final class ValoresSinDatosPersonales {

    private static final List<String> CAMPOS = List.of(
            "correo",
            "email",
            "telefono",
            "celular",
            "documento",
            "carnet",
            "numerocuenta",
            "clave",
            "contrasena",
            "token",
            "secreto");

    private ValoresSinDatosPersonales() {}

    public static JsonNode de(JsonNode valor) {
        if (valor == null) {
            return null;
        }
        if (valor.isObject()) {
            ObjectNode limpio = JsonNodeFactory.instance.objectNode();
            valor.properties().forEach(campo -> limpio.set(campo.getKey(), delCampo(campo.getKey(), campo.getValue())));
            return limpio;
        }
        if (valor.isArray()) {
            ArrayNode limpio = JsonNodeFactory.instance.arrayNode();
            valor.forEach(uno -> limpio.add(de(uno)));
            return limpio;
        }
        return valor.isTextual()
                ? JsonNodeFactory.instance.textNode(TextoSinDatosPersonales.de(valor.asText()))
                : valor;
    }

    private static JsonNode delCampo(String nombre, JsonNode valor) {
        String llano = nombre.toLowerCase(Locale.ROOT).replace("_", "");
        if (valor.isValueNode() && !valor.isNull() && !valor.isBoolean()) {
            // `clave` a secas es el nombre de un ajuste de configuracion, no una contrasena.
            if (llano.equals("clave")
                    || llano.startsWith("monto")
                    || llano.startsWith("importe")
                    || llano.startsWith("saldo")) {
                return valor;
            }
            // Un identificador (cuentaId, documento_id) no es el dato: lo cubre la regla general de textos.
            if (!llano.endsWith("id")
                    && (llano.equals("nit")
                            || llano.equals("ci")
                            || CAMPOS.stream().anyMatch(llano::contains))) {
                return JsonNodeFactory.instance.textNode(TextoSinDatosPersonales.TAPADO);
            }
        }
        return de(valor);
    }
}
