package bo.aportaya.plataforma.mensajeria;

import java.util.Locale;

/** CU-191 · Por que no salio un envio, en frases fijas. El texto del error se clasifica y NUNCA se devuelve. */
public final class MotivoDeEnvio {

    private MotivoDeEnvio() {}

    public static String enPalabras(String error) {
        if (error == null || error.isBlank() || error.equals("null")) {
            return "No quedó anotado por qué falló.";
        }
        String e = error.toLowerCase(Locale.ROOT);
        if (e.contains("timeout") || e.contains("expir") || e.contains("not present in metadata")) {
            return "La cola de mensajes no respondió a tiempo o el destino no existe.";
        }
        if (e.contains("too large")) {
            return "El mensaje es más grande de lo que la cola acepta.";
        }
        if (e.contains("authoriz") || e.contains("authentic")) {
            return "La cola de mensajes no le permitió al servicio enviarlo.";
        }
        if (e.contains("serializ")) {
            return "El servicio no pudo armar el mensaje.";
        }
        return "El envío falló. El detalle está en el registro del servicio, buscando el evento.";
    }
}
