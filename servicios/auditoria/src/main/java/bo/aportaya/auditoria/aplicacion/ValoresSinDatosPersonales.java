package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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
            "identificacion",
            "nacimiento",
            "apellido",
            "nombres",
            "nombrecompleto",
            "direccion",
            "domicilio",
            "numerocuenta",
            "cuentabancaria",
            "clave",
            "contrasena",
            "token",
            "secreto");

    private static final Set<String> EXACTOS = Set.of("nit", "ci", "dni", "tel", "cuenta", "cuentas");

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
        if (valor.isNumber()) {
            // Un numero pasa por la misma regla que un texto: cinco cifras o mas no se distinguen de un carnet.
            String escrito = valor.decimalValue().toPlainString();
            return escrito.equals(TextoSinDatosPersonales.de(escrito)) ? valor : tapado();
        }
        return valor.isTextual()
                ? JsonNodeFactory.instance.textNode(TextoSinDatosPersonales.de(valor.asText()))
                : valor;
    }

    private static JsonNode delCampo(String nombre, JsonNode valor) {
        String llano = nombre.toLowerCase(Locale.ROOT).replace("_", "");
        if (valor.isNull() || valor.isBoolean()) {
            return valor;
        }
        // Un identificador (cuentaId, documento_id) no es el dato: lo cubre la regla general.
        if (esSensible(llano) && !llano.endsWith("id")) {
            return tapado(); // con todo lo que cuelga
        }
        if (valor.isValueNode() && (llano.equals("clave") || esImporte(llano))) {
            return valor; // `clave` a secas es el nombre de un ajuste de configuracion, no una contrasena
        }
        return de(valor);
    }

    private static boolean esSensible(String llano) {
        return !llano.equals("clave")
                && (EXACTOS.contains(llano) || CAMPOS.stream().anyMatch(llano::contains));
    }

    private static boolean esImporte(String llano) {
        return !llano.contains("cuenta")
                && (llano.startsWith("monto") || llano.startsWith("importe") || llano.startsWith("saldo"));
    }

    private static JsonNode tapado() {
        return JsonNodeFactory.instance.textNode(TextoSinDatosPersonales.TAPADO);
    }
}
