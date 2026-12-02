package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El borde Kafka del aviso de acceso (B-06): el sobre del outbox ({@code event_id}, {@code type},
 * {@code correlation_id}) y la carga v1 de CU-08. Correcto, limite e invalido (regla 65): no hay broker en la prueba,
 * el registro de Kafka se arma a mano con el contrato de {@code EnvelopeDeEvento}.
 */
class ConsumidorDeAvisosDeAccesoTest {

    private static final UUID AFECTADO = UUID.fromString("0f000000-0000-4000-8000-000000000001");
    private static final UUID OFICIAL = UUID.fromString("0f000000-0000-4000-8000-000000000002");

    @Test
    @DisplayName("lee el sobre y la carga v1: accion, afectado, destinatarios sin repetir y correlacion")
    void leeLaV1() {
        UUID correlacion = UUID.randomUUID();
        var aviso = ConsumidorDeAvisosDeAccesoKafka.leer(registro(
                UUID.randomUUID().toString(),
                "identidad.aviso_de_acceso_solicitado",
                correlacion.toString(),
                carga("1", "CORREO", "[\"" + AFECTADO + "\",\"" + OFICIAL + "\",\"" + AFECTADO + "\"]")));

        assertThat(aviso.accion()).isEqualTo("ROL_ASIGNADO");
        assertThat(aviso.afectadoId()).isEqualTo(AFECTADO);
        assertThat(aviso.destinatarios()).containsExactly(AFECTADO, OFICIAL);
        assertThat(aviso.correlacion()).isEqualTo(correlacion);
    }

    @Test
    @DisplayName("rechaza un mensaje sin event_id, de otro tipo o sin correlacion")
    void rechazaElSobreIncompleto() {
        String valida = carga("1", "CORREO", "[\"" + AFECTADO + "\"]");
        assertThatThrownBy(() -> ConsumidorDeAvisosDeAccesoKafka.eventoId(registro(
                        null,
                        "identidad.aviso_de_acceso_solicitado",
                        UUID.randomUUID().toString(),
                        valida)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAvisosDeAccesoKafka.eventoId(registro(
                        "no-es-uuid",
                        "identidad.aviso_de_acceso_solicitado",
                        UUID.randomUUID().toString(),
                        valida)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAvisosDeAccesoKafka.leer(registro(
                        UUID.randomUUID().toString(),
                        "identidad.rol_asignado",
                        UUID.randomUUID().toString(),
                        valida)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAvisosDeAccesoKafka.leer(
                        registro(UUID.randomUUID().toString(), "identidad.aviso_de_acceso_solicitado", null, valida)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("rechaza una carga que no es la v1: otra version, otro canal, sin destinatarios o que no es JSON")
    void rechazaLaCargaAjena() {
        for (String carga : new String[] {
            carga("2", "CORREO", "[\"" + AFECTADO + "\"]"),
            carga("1", "WHATSAPP", "[\"" + AFECTADO + "\"]"),
            carga("1", "CORREO", "[]"),
            carga("1", "CORREO", "[\"no-es-uuid\"]"),
            "no es json",
            "[]",
            carga("1", "CORREO", "\"" + AFECTADO + "\""),
            carga("1", "CORREO", "[\"" + AFECTADO + "\"]")
                    .replace("\"accion\":\"ROL_ASIGNADO\"", "\"accion\":\"rol; drop\""),
            carga("1", "CORREO", "[\"" + AFECTADO + "\"]").replace("\"accion\":\"ROL_ASIGNADO\",", ""),
            carga("1", "CORREO", "[\"" + AFECTADO + "\"]").replace("\"version\":\"1\"", "\"version\":1"),
            carga("1", "CORREO", muchos())
        }) {
            assertThatThrownBy(() -> ConsumidorDeAvisosDeAccesoKafka.leer(registro(
                            UUID.randomUUID().toString(),
                            "identidad.aviso_de_acceso_solicitado",
                            UUID.randomUUID().toString(),
                            carga)))
                    .as(carga)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("rechaza un registro sin carga o con una cabecera vacia")
    void rechazaElRegistroVacio() {
        var sinCarga = registro(
                UUID.randomUUID().toString(),
                "identidad.aviso_de_acceso_solicitado",
                UUID.randomUUID().toString(),
                null);
        assertThatThrownBy(() -> ConsumidorDeAvisosDeAccesoKafka.leer(sinCarga))
                .isInstanceOf(IllegalArgumentException.class);
        var cabeceraVacia = registro(
                null, "identidad.aviso_de_acceso_solicitado", UUID.randomUUID().toString(), "{}");
        cabeceraVacia.headers().add("event_id", null);
        assertThatThrownBy(() -> ConsumidorDeAvisosDeAccesoKafka.eventoId(cabeceraVacia))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** 51 destinatarios: el contrato admite hasta 50 (el afectado y los oficiales de cumplimiento). */
    private static String muchos() {
        var lista = new StringBuilder("[");
        for (int i = 0; i < 51; i++) {
            lista.append(i == 0 ? "" : ",")
                    .append('"')
                    .append(UUID.randomUUID())
                    .append('"');
        }
        return lista.append(']').toString();
    }

    private static String carga(String version, String canal, String destinatarios) {
        return """
                {"version":"%s","eventoNotificable":"ACCESO_DE_OPERADOR_CAMBIADO","eventoOrigen":"identidad.rol_asignado",
                 "accion":"ROL_ASIGNADO","afectadoId":"%s","canal":"%s","destinatarios":%s}
                """
                .formatted(version, AFECTADO, canal, destinatarios);
    }

    private static ConsumerRecord<String, String> registro(
            String eventoId, String tipo, String correlacion, String valor) {
        var r = new ConsumerRecord<>(ConsumidorDeAvisosDeAccesoKafka.TEMA, 0, 0L, AFECTADO.toString(), valor);
        if (eventoId != null) {
            r.headers().add("event_id", eventoId.getBytes(StandardCharsets.UTF_8));
        }
        r.headers().add("type", tipo.getBytes(StandardCharsets.UTF_8));
        if (correlacion != null) {
            r.headers().add("correlation_id", correlacion.getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }
}
