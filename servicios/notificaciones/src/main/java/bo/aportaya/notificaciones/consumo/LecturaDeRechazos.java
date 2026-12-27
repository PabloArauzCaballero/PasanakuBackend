package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** La plata que no llego: cada aviso dice que paso, donde esta el dinero y que corregir. */
final class LecturaDeRechazos {

    private LecturaDeRechazos() {}

    /** El banco no acepto el envio de una entrega. El dinero sigue en el grupo, a la espera de una cuenta que sirva. */
    static List<Aviso> entrega(JsonNode cuerpo, UUID orden) {
        return LecturaDeMovimientos.deDinero("ENTREGA_NO_ENVIADA", "usuarioId", null, cuerpo, orden).stream()
                .map(a -> {
                    Map<String, String> variables = new HashMap<>(a.variables());
                    variables.put("motivo", motivo(cuerpo.path("codigoError").asText()));
                    return new Aviso(a.tipo(), a.usuarioId(), variables);
                })
                .toList();
    }

    /** El pago ya estaba confirmado y el banco devolvio la plata: sigue reservada para ese turno. Un aviso por orden devuelta. */
    static List<Aviso> devuelta(JsonNode cuerpo, UUID orden) {
        String motivo = LecturaDeMovimientos.texto(cuerpo, "motivo");
        return LecturaDeMovimientos.deDinero("ENTREGA_DEVUELTA", "usuarioId", null, cuerpo, orden).stream()
                .map(a -> new Aviso(
                        a.tipo(),
                        a.usuarioId(),
                        Map.of("monto", a.variables().get("monto"), "que_corregir", queCorregir(motivo))))
                .toList();
    }

    /** El banco no confirmo la recarga. Si la cerro la propia persona, ya lo sabe. */
    static List<Aviso> recarga(JsonNode cuerpo, UUID orden) {
        return "BANCO".equals(cuerpo.path("cerradaPor").asText())
                ? LecturaDeMovimientos.deDinero("RECARGA_NO_CONFIRMADA", "usuarioId", null, cuerpo, orden)
                : List.of();
    }

    /** Lo que la persona puede hacer. Un motivo que no conocemos pide revisar los datos. */
    private static String queCorregir(String motivo) {
        return switch (motivo) {
            case "CUENTA_INEXISTENTE" -> "El número de cuenta no existe: registrá la cuenta con el número correcto.";
            case "CUENTA_CERRADA" -> "La cuenta está cerrada: registrá otra cuenta a tu nombre.";
            case "TITULAR_NO_COINCIDE" -> "El nombre del titular no coincide: registrá una cuenta a tu nombre.";
            case "MONEDA_INCOMPATIBLE" -> "La cuenta es de otra moneda: registrá una en la moneda del grupo.";
            case "CUENTA_INACTIVA" -> "La cuenta no puede recibir depósitos: registrá otra cuenta a tu nombre.";
            default -> "Revisá los datos de tu cuenta de cobro.";
        };
    }

    /** El codigo del banco en palabras ({@code ReintentoDeDesembolso} de entregas). Uno nuevo se dice en general. */
    private static String motivo(String codigo) {
        return switch (codigo) {
            case "CUENTA_INEXISTENTE" -> "la cuenta no existe";
            case "CUENTA_CERRADA" -> "la cuenta está cerrada";
            case "CUENTA_INACTIVA" -> "la cuenta no recibe depósitos";
            case "TITULAR_NO_COINCIDE" -> "la cuenta no figura a tu nombre";
            case "MONEDA_INCOMPATIBLE" -> "la cuenta es de otra moneda";
            default -> "el banco no lo aceptó";
        };
    }
}
