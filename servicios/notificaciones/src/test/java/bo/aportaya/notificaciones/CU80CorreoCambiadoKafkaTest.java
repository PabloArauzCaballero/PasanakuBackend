package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDeCorreoCambiado;
import bo.aportaya.notificaciones.consumo.ConsumidorDeCorreoCambiadoKafka;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §6 · el oyente del aviso de correo cambiado, con el mensaje como llega de Kafka. */
class CU80CorreoCambiadoKafkaTest extends BaseDeAvisoDeAcceso {

    private static final String LLAVE = "1:llave-de-contacto-solo-para-pruebas-01";

    private static ConsumidorDeCorreoCambiadoKafka oyente() {
        return new ConsumidorDeCorreoCambiadoKafka(
                new AvisoDeCorreoCambiado(new Datos(dsl), new NotificacionRepositorio(), despachoCU, LLAVE, "1"));
    }

    private static ConsumerRecord<String, String> mensaje(UUID evento, String carga) {
        var registro = new ConsumerRecord<>("t", 0, 0L, "k", carga);
        registro.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        registro.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        registro.headers().add("type", "identidad.aviso_de_correo_cambiado".getBytes(StandardCharsets.UTF_8));
        return registro;
    }

    private static String carga(UUID persona) {
        return """
                {"version":"1","usuarioId":"%s","correoAnteriorCifrado":"","versionLlave":"1"}"""
                .formatted(persona);
    }

    private static void entregar(ConsumerRecord<String, String> registro) {
        comoServicio(() -> {
            oyente().alRecibir(registro);
            return null;
        });
    }

    private static int enBandeja(UUID persona) {
        return (Integer) dsl.fetchValue(
                "SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona);
    }

    private static UUID personaConBandeja() {
        fixtura.proveedor("BANDEJA_" + SufijoUnico.nuevo(), "IN_APP", 1, java.math.BigDecimal.ZERO, 100, true);
        return fixtura.usuario();
    }

    @Test
    @DisplayName("Dado el mismo mensaje dos veces · Cuando llega al oyente · Entonces hay un solo aviso")
    void repetidoAvisaUnaVez() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = personaConBandeja();
            var registro = mensaje(UUID.randomUUID(), carga(persona));

            entregar(registro);
            entregar(registro);

            assertThat(enBandeja(persona)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Dado un mensaje mal formado · Cuando llega al oyente · Entonces se rechaza sin avisar")
    void malFormadoNoAvisa() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = personaConBandeja();
            var sinVersion = carga(persona).replace("\"version\":\"1\",", "");
            var sinCabeceras = new ConsumerRecord<>("t", 0, 0L, "k", carga(persona));

            for (var roto : java.util.List.of(
                    mensaje(UUID.randomUUID(), "{" + persona),
                    mensaje(UUID.randomUUID(), sinVersion),
                    sinCabeceras)) {
                assertThatThrownBy(() -> entregar(roto))
                        .isInstanceOf(IllegalArgumentException.class)
                        // La cola muerta guarda el error: que no repita la carga.
                        .hasMessageNotContaining(persona.toString());
            }
            assertThat(enBandeja(persona)).isZero();
        });
    }
}
