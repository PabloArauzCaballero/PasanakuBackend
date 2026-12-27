package bo.aportaya.conversaciones.infraestructura.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.util.backoff.BackOff;
import org.springframework.util.backoff.BackOffExecution;

/** CU-145 · que falla se reintenta sin tope y cual sigue con el tope de todos. */
class ReintentoDeMiembrosTest {

    private static BackOff espera(String tema, String estado) {
        return ReintentoDeMiembros.espera(
                new ConsumerRecord<>(tema, 0, 0, "k", "v"),
                new IllegalStateException(new SQLException("sintetico", estado)),
                7);
    }

    @Test
    @DisplayName("con la base caida, los avisos de quien atiende se reintentan sin fin")
    void sinTope() {
        var turnos = espera(ConsumidorDeMiembrosKafka.TEMA, "08006").start();
        for (int i = 0; i < 1000; i++) {
            assertThat(turnos.nextBackOff()).isEqualTo(7).isNotEqualTo(BackOffExecution.STOP);
        }
    }

    @Test
    @DisplayName("rechaza trabar la cola por lo que la base rechaza por su contenido, y no toca los demas temas")
    void conElTopeDeTodos() {
        assertThat(espera(ConsumidorDeMiembrosKafka.TEMA, "23514")).isNull();
        assertThat(espera(ConsumidorDeMiembrosKafka.TEMA, "22001")).isNull();
        assertThat(espera("aportaya.otro.tema", "08006")).isNull();
    }
}
