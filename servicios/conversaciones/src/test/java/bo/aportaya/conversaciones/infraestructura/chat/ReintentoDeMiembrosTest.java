package bo.aportaya.conversaciones.infraestructura.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.TransactionSystemException;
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

    @ParameterizedTest
    @ValueSource(
            strings = {"08006", "08001", "40001", "40P01", "53300", "55P03", "57014", "57P01", "57P03", "58030", "25006"
            })
    @DisplayName("con la base caida, los avisos de quien atiende se reintentan sin fin")
    void sinTope(String estado) {
        var turnos = espera(ConsumidorDeMiembrosKafka.TEMA, estado).start();
        for (int i = 0; i < 1000; i++) {
            assertThat(turnos.nextBackOff()).isEqualTo(7).isNotEqualTo(BackOffExecution.STOP);
        }
    }

    @Test
    @DisplayName("sin conexion disponible en el grupo tambien se reintenta sin fin, aunque no traiga codigo")
    void sinConexion() {
        assertThat(de(new SQLTransientConnectionException("sintetico"))).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"23514", "22001", "42501", "42703", "42P01", "25P02", "P0001", "XX000"})
    @DisplayName("rechaza trabar la cola por lo que esperar no arregla: contenido, permiso, columna o regla de la base")
    void conElTopeDeTodos(String estado) {
        assertThat(espera(ConsumidorDeMiembrosKafka.TEMA, estado)).isNull();
    }

    @Test
    @DisplayName("rechaza trabar la cola por un defecto nuestro, y no toca los demas temas")
    void ajenoALaBase() {
        assertThat(de(new NullPointerException())).isNull();
        assertThat(espera("aportaya.otro.tema", "08006")).isNull();
    }

    @Test
    @DisplayName(
            "la conexion cortada con la transaccion abierta se reintenta sin fin, aunque el rollback tape la causa")
    void cortadaEnMedio() {
        assertThat(de(rollbackFallido())).isNotNull();

        var conCausa = rollbackFallido();
        conCausa.initApplicationException(new IllegalStateException(new SQLException("sintetico", "57P01")));
        assertThat(de(conCausa)).isNotNull();
    }

    @Test
    @DisplayName(
            "rechaza reintentar sin fin si lo que tapo el rollback, o una falla suprimida, no se arregla esperando")
    void loPermanenteManda() {
        var tapada = rollbackFallido();
        tapada.initApplicationException(new IllegalStateException(new SQLException("sintetico", "42501")));
        assertThat(de(tapada)).isNull();

        var suprimida = rollbackFallido();
        suprimida.addSuppressed(new SQLException("sintetico", "42501"));
        assertThat(de(suprimida)).isNull();

        var debajo = new SQLException("sin codigo", new SQLException("sintetico", "42501"));
        assertThat(de(debajo)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"55P03", "25006", "40P01"})
    @DisplayName("el eco de la transaccion fallida no le gana a la falla que la hizo fallar")
    void elEcoNoDecide(String estado) {
        assertThat(de(conEco(estado))).isNotNull();
    }

    @Test
    @DisplayName("rechaza reintentar sin fin lo permanente, aunque venga con el eco de la transaccion fallida")
    void loPermanenteConEco() {
        assertThat(de(conEco("42501"))).isNull();
    }

    private static Exception conEco(String estado) {
        var falla = new IllegalStateException(new SQLException("sintetico", estado));
        falla.addSuppressed(new IllegalStateException(new SQLException("sintetico", "25P02")));
        return falla;
    }

    private static TransactionSystemException rollbackFallido() {
        return new TransactionSystemException("sintetico", new SQLException("Connection is closed"));
    }

    private static BackOff de(Exception causa) {
        return ReintentoDeMiembros.espera(
                new ConsumerRecord<>(ConsumidorDeMiembrosKafka.TEMA, 0, 0, "k", "v"),
                new IllegalStateException(causa),
                7);
    }
}
