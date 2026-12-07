package bo.aportaya.conversaciones.dominio.chat;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

/**
 * Cursor opaco de las listas por (instante DESC, id DESC) (regla 96.6.2): atado al orden y al filtro con que se
 * emitio, para que un cursor de la bandeja no sirva en «mis conversaciones». Ilegible = 400 AP-VAL-02.
 */
public record Cursor(OffsetDateTime instante, UUID id) {

    /** El cursor no se pudo leer o es de otra lista. */
    public static final class Ilegible extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public Ilegible() {
            super("cursor ilegible");
        }
    }

    public String emitir(String filtro) {
        String claro = filtro + "|" + instante + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(claro.getBytes(StandardCharsets.UTF_8));
    }

    /** {@code null} o vacio: primera pagina. */
    public static Cursor leer(String opaco, String filtro) {
        if (opaco == null || opaco.isBlank()) {
            return null;
        }
        try {
            String claro = new String(Base64.getUrlDecoder().decode(opaco), StandardCharsets.UTF_8);
            String[] partes = claro.split("\\|", -1);
            if (partes.length != 3 || !partes[0].equals(filtro)) {
                throw new Ilegible();
            }
            return new Cursor(OffsetDateTime.parse(partes[1]), UUID.fromString(partes[2]));
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw new Ilegible();
        }
    }
}
