package bo.aportaya.publicidad.socios.dominio;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * El cursor opaco de los listados del portal y del backoffice de socios: (marca de tiempo, id) en base64url, para el
 * orden determinista {@code ORDER BY <marca> DESC, id DESC} (regla 96.6.2). No lleva datos de nadie. Uno ilegible es
 * entrada mal formada: 400 {@code AP-VAL-02}.
 */
public record Cursor(OffsetDateTime marca, UUID id) {

    public String codificar() {
        String plano =
                marca.toInstant().toEpochMilli() + ":" + marca.toInstant().getNano() + ":" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plano.getBytes(StandardCharsets.UTF_8));
    }

    public static Optional<Cursor> leer(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return Optional.empty();
        }
        try {
            String[] partes = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split(":");
            if (partes.length != 3) {
                throw invalido();
            }
            Instant instante = Instant.ofEpochMilli(Long.parseLong(partes[0]));
            instante = instante.plusNanos(Long.parseLong(partes[1]) % 1_000_000);
            return Optional.of(
                    new Cursor(OffsetDateTime.ofInstant(instante, ZoneOffset.UTC), UUID.fromString(partes[2])));
        } catch (IllegalArgumentException ilegible) {
            throw invalido();
        }
    }

    /** El limite pedido acotado a [1, maximo]; sin pedir, el de omision. */
    public static int limite(Integer pedido, int omision, int maximo) {
        if (pedido == null) {
            return omision;
        }
        if (pedido < 1 || pedido > maximo) {
            throw new ErrorDeSocio(400, "AP-VAL-02", "El limite pedido esta fuera de rango.");
        }
        return pedido;
    }

    private static ErrorDeSocio invalido() {
        return new ErrorDeSocio(400, "AP-VAL-02", "El cursor no es valido.");
    }
}
