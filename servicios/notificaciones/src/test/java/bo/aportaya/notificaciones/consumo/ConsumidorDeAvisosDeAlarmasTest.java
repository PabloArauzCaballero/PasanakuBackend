package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAlarmas.Alarma;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El sobre y la carga v1 de {@code identidad.aviso_a_superusuarios_solicitado}, como los escribe identidad. */
class ConsumidorDeAvisosDeAlarmasTest {

    private static final UUID PERSONA = UUID.fromString("0f000000-0000-4000-8000-000000000173");
    private static final String TIPO = "identidad.aviso_a_superusuarios_solicitado";

    private static String carga(String version, String destinatarios, String alarmas) {
        return "{\"version\":\"%s\",\"destinatarios\":%s,\"alarmas\":%s}".formatted(version, destinatarios, alarmas);
    }

    private static final String UNA = "[{\"codigo\":\"ALR-16\",\"situacion\":\"SIGUE\"}]";

    private static ConsumerRecord<String, String> mensaje(String tipo, String valor) {
        var r = new ConsumerRecord<>(ConsumidorDeAvisosDeAlarmasKafka.TEMA, 0, 0L, PERSONA.toString(), valor);
        r.headers().add("type", tipo.getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", PERSONA.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("lee las alarmas y los destinatarios sin repetir")
    void leeLaV1() {
        var aviso = ConsumidorDeAvisosDeAlarmasKafka.leer(
                mensaje(TIPO, carga("1", "[\"" + PERSONA + "\",\"" + PERSONA + "\"]", UNA)));

        assertThat(aviso.destinatarios()).containsExactly(PERSONA);
        assertThat(aviso.alarmas()).containsExactly(new Alarma("ALR-16", "SIGUE", false));
    }

    @Test
    @DisplayName("lee que es una prueba del pedido, con el numero que sea")
    void leeLaPrueba() {
        var aviso = ConsumidorDeAvisosDeAlarmasKafka.leer(mensaje(
                TIPO,
                carga(
                        "1",
                        "[\"" + PERSONA + "\"]",
                        "[{\"codigo\":\"ALR-16\",\"situacion\":\"DISPARADA\",\"prueba\":true}]")));

        assertThat(aviso.alarmas()).containsExactly(new Alarma("ALR-16", "DISPARADA", true));
    }

    @Test
    @DisplayName("rechaza otro tipo, otra version, sin alarmas, sin destinatarios o que no es JSON")
    void rechazaLoAjeno() {
        String personas = "[\"" + PERSONA + "\"]";
        for (var malo : List.of(
                mensaje("identidad.rol_asignado", carga("1", personas, UNA)),
                mensaje(TIPO, carga("2", personas, UNA)),
                mensaje(TIPO, carga("1", personas, "[]")),
                mensaje(TIPO, carga("1", "[]", UNA)),
                mensaje(TIPO, "no es json"),
                mensaje(TIPO, null))) {
            assertThatThrownBy(() -> ConsumidorDeAvisosDeAlarmasKafka.leer(malo))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
