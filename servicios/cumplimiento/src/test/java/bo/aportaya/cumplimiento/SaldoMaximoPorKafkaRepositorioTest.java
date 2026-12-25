package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Condicion 92 · Kafka REAL → este servicio entero, con su rol de base → la alerta. El mensaje es el del pacto. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext
class SaldoMaximoPorKafkaRepositorioTest extends BaseDeCumplimiento {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        SemillaDeUmbrales.encenderLosDelMotor();
        var base = BaseDePrueba.contenedor();
        String url = base.getJdbcUrl();
        String comoServicio = url + (url.contains("?") ? "&" : "?") + "options=-c%20role=svc_cumplimiento";
        registro.add("spring.datasource.url", () -> comoServicio);
        registro.add("spring.datasource.username", base::getUsername);
        registro.add("spring.datasource.password", base::getPassword);
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("cumplimiento.umbrales-uif.consumo.habilitado", () -> "false");
        registro.add("CUMPLIMIENTO_SERVICIO_CLAVE", () -> "");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @AfterAll
    static void apagar() {
        SemillaDeUmbrales.apagar();
    }

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Test
    @DisplayName("el aviso llega por Kafka y deja una sola alerta, aunque el libro lo emita dos veces")
    void unaAlerta() throws Exception {
        UUID regla = SaldoMaximoSuperadoRepositorioTest.encenderRegla(dslFixtura);
        UUID usuario = fixtura.usuario();
        String carga = "{\"usuarioId\":\"%s\",\"cuentaBilleteraId\":\"%s\",\"transaccionId\":\"%s\"}"
                .formatted(usuario, UUID.randomUUID(), UUID.randomUUID());
        for (int vez = 0; vez < 2; vez++) {
            UUID evento = UUID.randomUUID();
            var aviso = new ProducerRecord<String, String>("aportaya.nucleo_financiero.saldo_maximo_superado", carga);
            aviso.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
            aviso.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            kafka.send(aviso).get();
            Espera.hasta(
                    Duration.ofSeconds(40),
                    Duration.ofMillis(200),
                    "el aviso consumido",
                    () -> contar("SELECT count(*)::int FROM cumplimiento.evento_consumido WHERE id_evento = ?", evento)
                            == 1);
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.alerta_monitoreo_lft WHERE usuario_id = ? AND regla_monitoreo_id = ?",
                        usuario,
                        regla))
                .isEqualTo(1);
    }
}
