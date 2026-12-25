package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDePedidoVencido.PedidoVencido;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConsumidorDePedidosVencidosTest {

    private static final UUID ID = UUID.fromString("33333333-4444-4555-8666-777777777775");

    private static ConsumerRecord<String, String> mensaje(String valor) {
        var r = new ConsumerRecord<>(ConsumidorDePedidosVencidosKafka.TEMA, 0, 0L, ID.toString(), valor);
        r.headers().add("event_id", ID.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", ID.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("lee a quien avisarle y de que grupo")
    void lee() {
        String carga = "{\"pedidoId\":\"%1$s\",\"grupoId\":\"%1$s\",\"solicitadaPor\":\"%1$s\"}".formatted(ID);
        assertThat(ConsumidorDePedidosVencidosKafka.leer(mensaje(carga)))
                .isEqualTo(new PedidoVencido(ID, ID, ID, ID, ID));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "no es json", "{\"pedidoId\":\"x\"}"})
    @DisplayName("rechaza lo que no trae los tres identificadores")
    void rechaza(String carga) {
        assertThatThrownBy(() -> ConsumidorDePedidosVencidosKafka.leer(mensaje(carga)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
