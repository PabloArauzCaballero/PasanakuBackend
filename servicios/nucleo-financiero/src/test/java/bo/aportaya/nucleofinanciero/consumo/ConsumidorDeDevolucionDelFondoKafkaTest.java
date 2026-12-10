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
 * El borde con Kafka de la devolucion del fondo (D24), sin broker: lo que se lee del sobre de
 * {@code garantia.fondo_devuelto}. Doble de CONTRATO del productor: la forma de {@code CU29DevolverFondo}.
 */
class ConsumidorDeDevolucionDelFondoKafkaTest {

    private static ConsumerRecord<String, String> registro(String clave, String cuerpo) {
        var r = new ConsumerRecord<>("aportaya.garantia.fondo_devuelto", 0, 0L, clave, cuerpo);
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static String beneficiario(UUID participante, UUID usuario, String monto) {
        return "{\"participanteId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"%s\",\"moneda\":\"BOB\"}"
                .formatted(participante, usuario, monto);
    }

    @Test
    @DisplayName("correcto: lee el fondo (clave), el grupo y cada beneficiario con su usuario, monto y moneda")
    void correcto() {
        UUID fondo = UUID.randomUUID();
        UUID grupo = UUID.randomUUID();
        UUID participante = UUID.randomUUID();
        UUID usuario = UUID.randomUUID();
        var e = ConsumidorDeDevolucionDelFondoKafka.leer(registro(
                fondo.toString(),
                "{\"grupoId\":\"%s\",\"devoluciones\":[%s]}"
                        .formatted(grupo, beneficiario(participante, usuario, "75.00"))));

        assertThat(e.fondoId()).isEqualTo(fondo);
        assertThat(e.grupoId()).isEqualTo(grupo);
        assertThat(e.beneficiarios()).singleElement().satisfies(b -> {
            assertThat(b.participanteId()).isEqualTo(participante);
            assertThat(b.usuarioId()).isEqualTo(usuario);
            assertThat(b.monto().moneda()).isEqualTo(Moneda.BOB);
            assertThat(b.monto().monto()).isEqualByComparingTo("75.00");
        });
    }

    @Test
    @DisplayName(
            "limite: un evento anterior al campo (sin `devoluciones`) o con la lista vacia se lee sin beneficiarios")
    void limite() {
        UUID fondo = UUID.randomUUID();
        String grupo = UUID.randomUUID().toString();
        assertThat(ConsumidorDeDevolucionDelFondoKafka.leer(
                                registro(fondo.toString(), "{\"grupoId\":\"%s\"}".formatted(grupo)))
                        .beneficiarios())
                .isEmpty();
        assertThat(ConsumidorDeDevolucionDelFondoKafka.leer(
                                registro(fondo.toString(), "{\"grupoId\":\"%s\",\"devoluciones\":[]}".formatted(grupo)))
                        .beneficiarios())
                .isEmpty();
    }

    @Test
    @DisplayName(
            "invalido: sin clave del fondo, sin usuario, importe mal formado, moneda desconocida o lista que no es lista se RECHAZA")
    void invalido() {
        String fondo = UUID.randomUUID().toString();
        String grupo = UUID.randomUUID().toString();
        UUID p = UUID.randomUUID();
        UUID u = UUID.randomUUID();
        String cuerpo = "{\"grupoId\":\"%s\",\"devoluciones\":[%s]}".formatted(grupo, beneficiario(p, u, "10.00"));

        assertThatThrownBy(() -> ConsumidorDeDevolucionDelFondoKafka.leer(registro(null, cuerpo)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeDevolucionDelFondoKafka.leer(registro(
                        fondo,
                        "{\"grupoId\":\"%s\",\"devoluciones\":[{\"participanteId\":\"%s\",\"monto\":\"1.00\",\"moneda\":\"BOB\"}]}"
                                .formatted(grupo, p))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeDevolucionDelFondoKafka.leer(registro(
                        fondo,
                        "{\"grupoId\":\"%s\",\"devoluciones\":[%s]}".formatted(grupo, beneficiario(p, u, "diez")))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeDevolucionDelFondoKafka.leer(registro(
                        fondo,
                        "{\"grupoId\":\"%s\",\"devoluciones\":[%s]}"
                                .formatted(grupo, beneficiario(p, u, "1.00").replace("BOB", "XXX")))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeDevolucionDelFondoKafka.leer(
                        registro(fondo, "{\"grupoId\":\"%s\",\"devoluciones\":\"no-es-lista\"}".formatted(grupo))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
