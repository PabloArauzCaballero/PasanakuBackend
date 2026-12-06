package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El borde Kafka del push del chat (L2): el sobre del outbox y la carga v1 de {@code mensaje_recibido}. Correcto,
 * limite e invalido (regla 65). No hay broker: el registro se arma a mano con el contrato de {@code EnvelopeDeEvento}.
 */
class ConsumidorDeMensajesDeChatLecturaTest {

    private static final UUID CONVERSACION = UUID.fromString("0c000000-0000-4000-8000-000000000001");
    private static final UUID MENSAJE = UUID.fromString("0c000000-0000-4000-8000-000000000002");
    private static final UUID A = UUID.fromString("0c000000-0000-4000-8000-0000000000a1");
    private static final UUID B = UUID.fromString("0c000000-0000-4000-8000-0000000000a2");

    @Test
    @DisplayName("correcto: lee la carga v1 con sus destinatarios y el event_id del sobre")
    void leeLaV1() {
        UUID evento = UUID.randomUUID();
        var registro = registro(
                evento.toString(), ConsumidorDeMensajesDeChatKafka.TIPO, carga("[\"" + A + "\",\"" + B + "\"]"));

        var leido = ConsumidorDeMensajesDeChatKafka.leer(registro, 20);

        assertThat(leido.conversacionId()).isEqualTo(CONVERSACION);
        assertThat(leido.mensajeId()).isEqualTo(MENSAJE);
        assertThat(leido.ladoDestino()).isEqualTo("CLIENTE");
        assertThat(leido.destinatarios()).containsExactly(A, B);
        assertThat(ConsumidorDeMensajesDeChatKafka.eventoId(registro)).isEqualTo(evento);
    }

    @Test
    @DisplayName("limite: exactamente el maximo de destinatarios pasa; uno mas se rechaza; lista vacia es valida")
    void elMaximoEsElBorde() {
        String tres = "[\"" + A + "\",\"" + B + "\",\"" + UUID.randomUUID() + "\"]";
        assertThat(ConsumidorDeMensajesDeChatKafka.leer(
                                registro(
                                        UUID.randomUUID().toString(),
                                        ConsumidorDeMensajesDeChatKafka.TIPO,
                                        carga(tres)),
                                3)
                        .destinatarios())
                .hasSize(3);
        assertThatThrownBy(() -> ConsumidorDeMensajesDeChatKafka.leer(
                        registro(UUID.randomUUID().toString(), ConsumidorDeMensajesDeChatKafka.TIPO, carga(tres)), 2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mas de 2");
        assertThat(ConsumidorDeMensajesDeChatKafka.leer(
                                registro(
                                        UUID.randomUUID().toString(),
                                        ConsumidorDeMensajesDeChatKafka.TIPO,
                                        carga("[]")),
                                20)
                        .destinatarios())
                .isEmpty();
    }

    @Test
    @DisplayName("invalido: sobre sin event_id, con otro tipo, sin carga o con carga ilegible")
    void rechazaElSobreIncompleto() {
        String valida = carga("[\"" + A + "\"]");
        assertThatThrownBy(() -> ConsumidorDeMensajesDeChatKafka.eventoId(
                        registro(null, ConsumidorDeMensajesDeChatKafka.TIPO, valida)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("event_id");
        assertThatThrownBy(() -> ConsumidorDeMensajesDeChatKafka.eventoId(
                        registro("no-es-uuid", ConsumidorDeMensajesDeChatKafka.TIPO, valida)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeMensajesDeChatKafka.leer(
                        registro(UUID.randomUUID().toString(), "otro.tipo", valida), 20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tipo inesperado");
        assertThatThrownBy(() -> ConsumidorDeMensajesDeChatKafka.leer(
                        registro(UUID.randomUUID().toString(), ConsumidorDeMensajesDeChatKafka.TIPO, null), 20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sin carga");
        assertThatThrownBy(() -> ConsumidorDeMensajesDeChatKafka.leer(
                        registro(UUID.randomUUID().toString(), ConsumidorDeMensajesDeChatKafka.TIPO, "{no es json"),
                        20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ilegible");
    }

    @Test
    @DisplayName(
            "invalido: destinatarios ausentes o que no son lista, campos faltantes o con otro tipo, id que no es UUID")
    void rechazaLaCargaMalFormada() {
        String sinLista = "{\"conversacionId\":\"" + CONVERSACION + "\",\"mensajeId\":\"" + MENSAJE
                + "\",\"ladoDestino\":\"CLIENTE\"}";
        String noEsLista = "{\"conversacionId\":\"" + CONVERSACION + "\",\"mensajeId\":\"" + MENSAJE
                + "\",\"ladoDestino\":\"CLIENTE\",\"destinatarios\":\"x\"}";
        String sinMensaje =
                "{\"conversacionId\":\"" + CONVERSACION + "\",\"ladoDestino\":\"CLIENTE\",\"destinatarios\":[]}";
        String ladoNumerico = "{\"conversacionId\":\"" + CONVERSACION + "\",\"mensajeId\":\"" + MENSAJE
                + "\",\"ladoDestino\":7,\"destinatarios\":[]}";
        for (String mala : new String[] {sinLista, noEsLista, sinMensaje, ladoNumerico, carga("[\"no-es-uuid\"]")}) {
            assertThatThrownBy(() -> ConsumidorDeMensajesDeChatKafka.leer(
                            registro(UUID.randomUUID().toString(), ConsumidorDeMensajesDeChatKafka.TIPO, mala), 20))
                    .as(mala)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    private static String carga(String destinatarios) {
        return "{\"conversacionId\":\"" + CONVERSACION + "\",\"mensajeId\":\"" + MENSAJE
                + "\",\"ladoDestino\":\"CLIENTE\",\"destinatarios\":" + destinatarios + "}";
    }

    private static ConsumerRecord<String, String> registro(String eventoId, String tipo, String valor) {
        var registro = new ConsumerRecord<String, String>(ConsumidorDeMensajesDeChatKafka.TEMA, 0, 0L, "k", valor);
        if (eventoId != null) {
            registro.headers().add(new RecordHeader("event_id", eventoId.getBytes(StandardCharsets.UTF_8)));
        }
        registro.headers().add(new RecordHeader("type", tipo.getBytes(StandardCharsets.UTF_8)));
        return registro;
    }
}
