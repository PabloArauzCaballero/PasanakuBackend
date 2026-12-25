package bo.aportaya.plataforma.pruebas;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Un evento que ya estaba en Kafka cuando el servicio arranca por primera vez. Cada servicio con oyentes tiene una prueba
 * que lo publica en {@code @BeforeAll}, antes de que exista el contexto de Spring, y mira que se haya procesado una vez.
 *
 * <p>La prueba lleva su propio {@code spring.application.name}: los grupos de consumo son nuevos, sin posicion guardada. Y
 * NO fuerza {@code auto-offset-reset}: vale el del {@code application.yml}, que es lo que se prueba.
 */
public final class PublicadoAntesDeArrancar {

    private static final Duration ESPERA = Duration.ofSeconds(60);

    private PublicadoAntesDeArrancar() {}

    /** Lo publica dos veces, con el mismo {@code event_id}: la entrega es al menos una vez. */
    public static UUID publicar(String tipo, UUID agregado, String carga) throws IOException, InterruptedException {
        UUID evento = UUID.randomUUID();
        // El productor de consola del mismo broker: este modulo no depende del cliente de Kafka.
        String linea = "event_id:" + evento + ",correlation_id:" + UUID.randomUUID() + ",type:" + tipo + ",occurred_at:"
                + Instant.now() + "|" + agregado + "|" + carga;
        var salida = BaseDePrueba.kafka()
                .execInContainer(
                        "sh",
                        "-c",
                        "printf '%s\\n%s\\n' \"$1\" \"$1\" | /opt/kafka/bin/kafka-console-producer.sh"
                                + " --bootstrap-server localhost:9093 --topic \"$2\" --property parse.headers=true"
                                + " --property parse.key=true --property headers.delimiter='|' --property key.separator='|'"
                                + " --property headers.key.separator=:",
                        "publicar",
                        linea,
                        "aportaya." + tipo);
        if (salida.getExitCode() != 0) {
            throw new IllegalStateException("No se pudo publicar " + tipo + ": " + salida.getStderr());
        }
        return evento;
    }

    /** Cuantas veces quedo procesado. Espera a que sea al menos una; 0 si no llego nunca. */
    public static int vecesProcesado(String esquema, UUID evento) throws SQLException, InterruptedException {
        Instant limite = Instant.now().plus(ESPERA);
        int veces = marcas(esquema, evento);
        while (veces == 0 && Instant.now().isBefore(limite)) {
            Thread.sleep(200);
            veces = marcas(esquema, evento);
        }
        return veces;
    }

    private static int marcas(String esquema, UUID evento) throws SQLException {
        if (!esquema.matches("[a-z_]+")) {
            throw new IllegalArgumentException("esquema: " + esquema);
        }
        try (var c = BaseDePrueba.conexion();
                var s = c.prepareStatement(
                        "select count(*) from %s.evento_consumido where id_evento = ?".formatted(esquema))) {
            s.setObject(1, evento);
            try (var r = s.executeQuery()) {
                r.next();
                return r.getInt(1);
            }
        }
    }
}
