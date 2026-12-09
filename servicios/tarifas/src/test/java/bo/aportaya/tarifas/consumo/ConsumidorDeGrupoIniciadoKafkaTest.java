package bo.aportaya.tarifas.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El borde con Kafka de {@code grupos.grupo_iniciado}, sin broker (doble de CONTRATO: el cuerpo real trae ademas el
 * periodo, la moneda y los cupos, que a este consumidor no le importan). Tres niveles: correcto, limite e invalido.
 */
class ConsumidorDeGrupoIniciadoKafkaTest {

    private static final UUID EVENTO = UUID.randomUUID();
    private static final UUID CORRELACION = UUID.randomUUID();

    private static ConsumerRecord<String, String> registro(String cuerpo, String... cabeceras) {
        var r = new ConsumerRecord<>("aportaya.grupos.grupo_iniciado", 0, 0L, "clave", cuerpo);
        for (int i = 0; i < cabeceras.length; i += 2) {
            r.headers().add(cabeceras[i], cabeceras[i + 1].getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    private static final String[] CABECERAS = {"event_id", EVENTO.toString(), "correlation_id", CORRELACION.toString()};

    @Test
    @DisplayName("correcto: lee el evento, la correlacion y el grupo")
    void correcto() {
        UUID grupo = UUID.randomUUID();
        var leido = ConsumidorDeGrupoIniciadoKafka.leer(
                registro("{\"grupoId\":\"%s\",\"moneda\":\"BOB\"}".formatted(grupo), CABECERAS));
        assertThat(leido.eventoId()).isEqualTo(EVENTO);
        assertThat(leido.correlationId()).isEqualTo(CORRELACION);
        assertThat(leido.grupoId()).isEqualTo(grupo);
    }

    @Test
    @DisplayName("limite: el cuerpo trae campos de mas (periodo, cupos) y se ignoran; el UUID va en mayusculas")
    void limite() {
        UUID grupo = UUID.randomUUID();
        var cuerpo = "{\"grupoId\":\"%s\",\"periodo\":{\"numero\":1},\"cupos\":[]}"
                .formatted(grupo.toString().toUpperCase(java.util.Locale.ROOT));
        assertThat(ConsumidorDeGrupoIniciadoKafka.leer(registro(cuerpo, CABECERAS))
                        .grupoId())
                .isEqualTo(grupo);
    }

    @Test
    @DisplayName("invalido: sin cabecera, sin grupoId, UUID roto, JSON roto o cuerpo que no es objeto se RECHAZA")
    void invalido() {
        String id = UUID.randomUUID().toString();
        String bueno = "{\"grupoId\":\"%s\"}".formatted(id);
        assertThatThrownBy(() -> ConsumidorDeGrupoIniciadoKafka.leer(registro(bueno, "correlation_id", id)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeGrupoIniciadoKafka.leer(registro(bueno, "event_id", id)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeGrupoIniciadoKafka.leer(registro("{\"otro\":1}", CABECERAS)))
                .hasMessageContaining("grupoId");
        assertThatThrownBy(() -> ConsumidorDeGrupoIniciadoKafka.leer(registro("{\"grupoId\":\"x\"}", CABECERAS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeGrupoIniciadoKafka.leer(registro("no es json", CABECERAS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeGrupoIniciadoKafka.leer(registro("[1]", CABECERAS)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
