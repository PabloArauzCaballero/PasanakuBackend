package bo.aportaya.nucleofinanciero.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Moneda;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El borde con Kafka de la comision devuelta, sin broker: lo que se lee del sobre de {@code tarifas.comision_devuelta}.
 * Doble de CONTRATO del productor: la carga de {@code CU33DevolverComision.autorizar} (Map.of con cadenas; {@code total}
 * es {@code Boolean.toString}) y la clave del outbox = la devolucion.
 */
class ConsumidorDeComisionDevueltaKafkaTest {

    private static ConsumerRecord<String, String> registro(String clave, String cuerpo) {
        var r = new ConsumerRecord<>("aportaya.tarifas.comision_devuelta", 0, 0L, clave, cuerpo);
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static String cuerpo(UUID devengo, String monto, String moneda, String total) {
        String m = moneda == null ? "" : ",\"moneda\":\"%s\"".formatted(moneda);
        return "{\"devengoId\":\"%s\",\"monto\":\"%s\"%s,\"motivo\":\"ERROR_DE_TARIFA\",\"total\":\"%s\"}"
                .formatted(devengo, monto, m, total);
    }

    @Test
    @DisplayName("correcto: lee la devolucion (clave), el devengo, el monto con su moneda y si es total")
    void correcto() {
        UUID devolucion = UUID.randomUUID();
        UUID devengo = UUID.randomUUID();

        var e = ConsumidorDeComisionDevueltaKafka.leer(
                registro(devolucion.toString(), cuerpo(devengo, "18.00", "BOB", "true")));

        assertThat(e.devolucionId()).isEqualTo(devolucion);
        assertThat(e.devengoId()).isEqualTo(devengo);
        assertThat(e.monto()).isEqualByComparingTo("18.00");
        assertThat(e.moneda()).contains(Moneda.BOB);
        assertThat(e.total()).isTrue();
        assertThat(e.eventoId()).isNotNull();
        assertThat(e.correlationId()).isNotNull();
    }

    @Test
    @DisplayName("limite: un evento anterior al campo moneda se lee sin moneda; total=false se lee como parcial")
    void limite() {
        var e = ConsumidorDeComisionDevueltaKafka.leer(
                registro(UUID.randomUUID().toString(), cuerpo(UUID.randomUUID(), "0.01", null, "false")));

        assertThat(e.moneda()).isEmpty();
        assertThat(e.total()).isFalse();
        assertThat(e.monto()).isEqualByComparingTo("0.01");
    }

    @Test
    @DisplayName(
            "invalido: sin clave, sin cabecera, cuerpo que no es JSON, devengo no UUID, monto mal formado, moneda desconocida o en blanco, total ambiguo -> se RECHAZA")
    void invalido() {
        String clave = UUID.randomUUID().toString();
        UUID devengo = UUID.randomUUID();

        assertThatThrownBy(() ->
                        ConsumidorDeComisionDevueltaKafka.leer(registro(null, cuerpo(devengo, "1.00", "BOB", "false"))))
                .isInstanceOf(IllegalArgumentException.class);
        var sinCabecera = new ConsumerRecord<>(
                "aportaya.tarifas.comision_devuelta", 0, 0L, clave, cuerpo(devengo, "1.00", "BOB", "false"));
        assertThatThrownBy(() -> ConsumidorDeComisionDevueltaKafka.leer(sinCabecera))
                .isInstanceOf(IllegalArgumentException.class);
        for (String malo : new String[] {
            "no es json",
            "{\"devengoId\":\"x\",\"monto\":\"1.00\",\"moneda\":\"BOB\",\"total\":\"false\"}",
            cuerpo(devengo, "uno", "BOB", "false"),
            cuerpo(devengo, "1.00", "XYZ", "false"),
            cuerpo(devengo, "1.00", " ", "false"),
            cuerpo(devengo, "1.00", "BOB", "si"),
            "{\"devengoId\":\"%s\",\"moneda\":\"BOB\",\"total\":\"false\"}".formatted(devengo)
        }) {
            assertThatThrownBy(() -> ConsumidorDeComisionDevueltaKafka.leer(registro(clave, malo)))
                    .as(malo)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
