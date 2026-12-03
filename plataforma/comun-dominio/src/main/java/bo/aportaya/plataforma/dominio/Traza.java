package bo.aportaya.plataforma.dominio;

import java.util.Objects;

/**
 * El identificador que atraviesa los catorce servicios y llega hasta el consumidor de
 * Kafka.
 *
 * <p>Es lo que convierte «algo fallo en produccion» en «fallo esta operacion, de este
 * usuario, en este caso de uso». Sin el, catorce procesos escriben catorce registros
 * que nadie puede coser.
 */
public record Traza(String id) {

    public Traza {
        Objects.requireNonNull(id, "id de traza");
        if (id.isBlank()) {
            throw new ErrorDeDominio("Una traza en blanco no traza nada");
        }
    }

    private static final java.util.regex.Pattern UUID_CANONICO = java.util.regex.Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final java.util.regex.Pattern HEX_32 = java.util.regex.Pattern.compile("[0-9a-fA-F]{32}");

    /**
     * La UNICA regla de lo que se acepta como identificador de traza venga de donde venga (cabecera HTTP
     * {@code X-Request-Id}, cabeceras {@code trace_id}/{@code correlation_id}/{@code event_id} de Kafka, metadatos del
     * outbox): un UUID canonico, o los 32 hex de NGINX ({@code $request_id}) que se llevan a UUID. Devuelve el UUID en
     * minusculas, o vacio si no cumple.
     *
     * <p>R5-12 / R12-03 / R12-13 (REV-5, REV-12): un valor libre llegaba al {@code UUID.fromString} de los casos de uso
     * (500), al MDC (lineas forjadas en la consola, JSON roto en el appender estructurado) y al outbox, que lo
     * reenviaba aguas abajo. Quien recibe vacio NO propaga el valor: usa otro valido o genera uno nuevo.
     */
    public static java.util.Optional<String> canonico(String valor) {
        if (valor == null) {
            return java.util.Optional.empty();
        }
        String limpio = valor.trim();
        if (HEX_32.matcher(limpio).matches()) {
            limpio = new StringBuilder(limpio)
                    .insert(20, '-')
                    .insert(16, '-')
                    .insert(12, '-')
                    .insert(8, '-')
                    .toString();
        }
        return UUID_CANONICO.matcher(limpio).matches()
                ? java.util.Optional.of(limpio.toLowerCase(java.util.Locale.ROOT))
                : java.util.Optional.empty();
    }

    public static Traza nueva(Ids ids) {
        return new Traza(ids.nuevo().toString());
    }

    @Override
    public String toString() {
        return id;
    }
}
