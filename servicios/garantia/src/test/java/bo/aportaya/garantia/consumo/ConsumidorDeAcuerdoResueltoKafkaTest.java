package bo.aportaya.garantia.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H3.S4.M5 · el borde con Kafka lee el sobre de `grupos.acuerdo_resuelto` o lo rechaza entero. */
class ConsumidorDeAcuerdoResueltoKafkaTest {

    private static final UUID GRUPO = UUID.fromString("f6400000-0000-4000-8000-000000000001");

    private static ConsumerRecord<String, String> registro(String cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<>("aportaya.grupos.acuerdo_resuelto", 0, 0L, "k", cuerpo);
        if (conCabeceras) {
            r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("correcto · lee grupo, estado y tipo")
    void correcto() {
        var a = ConsumidorDeAcuerdoResueltoKafka.leer(registro(
                "{\"grupoId\":\"%s\",\"estado\":\"APROBADO\",\"tipo\":\"DISOLUCION\"}".formatted(GRUPO), true));
        assertThat(a.grupoId()).isEqualTo(GRUPO);
        assertThat(a.estado()).isEqualTo("APROBADO");
        assertThat(a.tipo()).isEqualTo("DISOLUCION");
    }

    @Test
    @DisplayName("limite · un evento anterior sin `tipo` se lee con tipo vacio (no se ejecuta nada sin saber que es)")
    void sinTipo() {
        var a = ConsumidorDeAcuerdoResueltoKafka.leer(
                registro("{\"grupoId\":\"%s\",\"estado\":\"APROBADO\"}".formatted(GRUPO), true));
        assertThat(a.tipo()).isEmpty();
    }

    @Test
    @DisplayName("invalido · cuerpo que no es objeto, sin grupo, grupo mal formado o sin cabeceras: se rechaza")
    void invalidos() {
        assertThatThrownBy(() -> ConsumidorDeAcuerdoResueltoKafka.leer(registro("[1]", true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAcuerdoResueltoKafka.leer(registro("{\"estado\":\"APROBADO\"}", true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAcuerdoResueltoKafka.leer(
                        registro("{\"grupoId\":\"no-uuid\",\"estado\":\"APROBADO\"}", true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAcuerdoResueltoKafka.leer(
                        registro("{\"grupoId\":\"%s\",\"estado\":\"APROBADO\"}".formatted(GRUPO), false)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAcuerdoResueltoKafka.leer(registro("no es json", true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
