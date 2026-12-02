package bo.aportaya.aportes.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.MockConsumer;
import org.apache.kafka.clients.consumer.OffsetResetStrategy;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R8-13 · la relectura del topico contra el {@code MockConsumer} de kafka-clients (DOBLE declarado del broker: el broker
 * real se ejercita en el stack, `evidencia/h6-escenario-rev8.txt`). Correcto: lee todo lo anterior a la vuelta, de todas
 * las particiones. Limite: lo que llega despues de los offsets finales tomados al empezar no entra; un topico sin
 * particiones devuelve vacio. Invalido: si no se llega al final dentro del plazo, falla.
 */
class RelecturaDePeriodosAbiertosKafkaTest {

    private static final String T = RelecturaDePeriodosAbiertosKafka.TOPICO;
    private static final TopicPartition P0 = new TopicPartition(T, 0);
    private static final TopicPartition P1 = new TopicPartition(T, 1);

    private static MockConsumer<String, String> consumidorConDosParticiones(long fin0, long fin1) {
        var c = new MockConsumer<String, String>(OffsetResetStrategy.EARLIEST);
        c.updatePartitions(
                T, List.of(new PartitionInfo(T, 0, null, null, null), new PartitionInfo(T, 1, null, null, null)));
        c.updateBeginningOffsets(Map.of(P0, 0L, P1, 0L));
        c.updateEndOffsets(Map.of(P0, fin0, P1, fin1));
        return c;
    }

    private static ConsumerRecord<String, String> r(TopicPartition tp, long offset) {
        return new ConsumerRecord<>(T, tp.partition(), offset, "k", "{}");
    }

    @Test
    @DisplayName("lee desde el principio todo lo publicado antes de empezar, en las dos particiones")
    void leeTodoLoAnterior() {
        var c = consumidorConDosParticiones(2, 1);
        c.schedulePollTask(() -> {
            c.addRecord(r(P0, 0));
            c.addRecord(r(P0, 1));
            c.addRecord(r(P1, 0));
        });

        var leidos = new RelecturaDePeriodosAbiertosKafka(() -> c).desdeElPrincipio(Duration.ofSeconds(5));

        assertThat(leidos).hasSize(3);
    }

    @Test
    @DisplayName("lo publicado despues de los offsets finales tomados al empezar no entra en la vuelta")
    void noLeeLoQueLlegaDespues() {
        var c = consumidorConDosParticiones(1, 0);
        c.schedulePollTask(() -> {
            c.addRecord(r(P0, 0));
            c.addRecord(r(P0, 1));
        });

        var leidos = new RelecturaDePeriodosAbiertosKafka(() -> c).desdeElPrincipio(Duration.ofSeconds(5));

        assertThat(leidos).extracting(ConsumerRecord::offset).containsExactly(0L);
    }

    @Test
    @DisplayName("un topico que todavia no tiene particiones devuelve vacio")
    void sinParticiones() {
        var c = new MockConsumer<String, String>(OffsetResetStrategy.EARLIEST);

        assertThat(new RelecturaDePeriodosAbiertosKafka(() -> c).desdeElPrincipio(Duration.ofSeconds(1)))
                .isEmpty();
    }

    @Test
    @DisplayName("si no llega a los offsets finales dentro del plazo, falla en vez de devolver una lectura a medias")
    void plazoVencido() {
        var c = consumidorConDosParticiones(3, 0);
        c.schedulePollTask(() -> c.addRecord(r(P0, 0)));

        assertThatThrownBy(() -> new RelecturaDePeriodosAbiertosKafka(() -> c).desdeElPrincipio(Duration.ofMillis(600)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no llego al final");
    }
}
