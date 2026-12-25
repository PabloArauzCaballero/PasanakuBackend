package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.CifradoDeContacto.Cifrado;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El borde Kafka del correo de contacto: correcto, limite e invalido. Doble declarado: el registro se arma a mano. */
class ConsumidorDeCorreosDeContactoTest {

    private static final String TIPO = "identidad.correo_de_contacto_actualizado";
    private static final UUID PERSONA = UUID.fromString("0f000000-0000-4000-8000-000000000001");
    private static final String CARGA = "{\"version\":\"1\",\"usuarioId\":\"" + PERSONA
            + "\",\"correoCifrado\":\"enc:v1:abc\",\"versionLlave\":\"3\",\"vigenteDesde\":\"2026-12-25T12:00:00Z\"}";

    @Test
    @DisplayName("lee la carga v1, tambien la que dice que ya no hay correo")
    void lee() {
        var contacto = ConsumidorDeCorreosDeContactoKafka.leer(registro(TIPO, CARGA));
        assertThat(contacto.usuarioId()).isEqualTo(PERSONA);
        assertThat(contacto.correo()).contains(new Cifrado(3, "enc:v1:abc"));
        assertThat(ConsumidorDeCorreosDeContactoKafka.leer(registro(TIPO, CARGA.replace("enc:v1:abc", "")))
                        .correo())
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza otro tipo, otra version, un campo faltante, una fecha o un id ilegibles y lo que no es JSON")
    void rechaza() {
        assertThatThrownBy(() -> ConsumidorDeCorreosDeContactoKafka.leer(registro("identidad.otro", CARGA)))
                .isInstanceOf(IllegalArgumentException.class);
        for (String carga : new String[] {
            null,
            "no es json",
            "[]",
            CARGA.replace("\"version\":\"1\"", "\"version\":\"2\""),
            CARGA.replace("\"correoCifrado\":\"enc:v1:abc\",", ""),
            CARGA.replace("\"versionLlave\":\"3\"", "\"versionLlave\":\"x\""),
            CARGA.replace("2026-12-25T12:00:00Z", "ayer"),
            CARGA.replace(PERSONA.toString(), "no-es-uuid")
        }) {
            assertThatThrownBy(() -> ConsumidorDeCorreosDeContactoKafka.leer(registro(TIPO, carga)))
                    .as(carga)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    private static ConsumerRecord<String, String> registro(String tipo, String carga) {
        var registro = new ConsumerRecord<>("aportaya." + TIPO, 0, 0L, PERSONA.toString(), carga);
        registro.headers().add("type", tipo.getBytes(StandardCharsets.UTF_8));
        registro.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return registro;
    }
}
