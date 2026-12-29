package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.SemillaDeUmbrales;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Condicion 125 de punta a punta: identidad aprobada → Kafka REAL → este servicio entero, con su rol de base → cribado → freno →
 * Kafka REAL. Lo que lee la prueba es lo que leen {@code nucleo-financiero} y {@code entregas}, que lo prueban con su propio
 * servicio contra el mismo pacto.
 *
 * <p>Dobles declarados (regla 65): identidad, kyc y las listas.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext
@org.springframework.test.context.ActiveProfiles("test") // las listas simuladas solo se admiten en local o test
class CribadoDePuntaAPuntaRepositorioTest extends BaseDeCribados {

    private static final Duration PLAZO = Duration.ofSeconds(60);
    private static final Duration CADA = Duration.ofMillis(200);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DoblesDelCribado FUENTES = new DoblesDelCribado();

    @TestConfiguration
    static class Dobles {
        @Bean
        @Primary
        DoblesDelCribado identidadYKyc() {
            return FUENTES;
        }
    }

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        SemillaDeUmbrales.encenderLosDelMotor(); // sin ellos el servicio no arranca
        var base = BaseDePrueba.contenedor();
        String url = base.getJdbcUrl();
        registro.add(
                "spring.datasource.url",
                () -> url + (url.contains("?") ? "&" : "?") + "options=-c%20role=svc_cumplimiento");
        registro.add("spring.datasource.username", base::getUsername);
        registro.add("spring.datasource.password", base::getPassword);
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.outbox.habilitado", () -> "true"); // comun-pruebas lo apaga por omision
        registro.add("cumplimiento.cribado.recorrido.cada", () -> "PT1S");
        registro.add("cumplimiento.cribado.personas.habilitado", () -> "true");
        registro.add("cumplimiento.cribado.doble.habilitado", () -> "true");
        registro.add("cumplimiento.cribado.doble.registros", () -> "Persona Sintetica Listada|1234567 LP");
        registro.add("CUMPLIMIENTO_SERVICIO_CLAVE", () -> "");
        registro.add("CRIBADO_HUELLA_CLAVE", () -> "clave-sintetica-de-treinta-y-dos-o-mas");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @AfterAll
    static void apagarUmbrales() {
        SemillaDeUmbrales.apagar();
    }

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private CU143ResolverCribado resolucion;

    @Autowired
    private LiberarSalidas liberacion;

    private static UUID persona(String nombre, String documento) {
        UUID id = usuario();
        FUENTES.persona(id, nombre, documento, null);
        return id;
    }

    private void identidadAprobada(UUID persona) throws Exception {
        var aviso = new ProducerRecord<>(
                "aportaya.kyc.verificacion_resuelta",
                persona.toString(),
                "{\"decision\":\"APROBADA\",\"usuarioId\":\"%s\",\"verificacionId\":\"%s\"}"
                        .formatted(persona, UUID.randomUUID()));
        for (String cabecera : List.of("event_id", "correlation_id")) {
            aviso.headers().add(cabecera, UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        // Dos veces, como puede entregarlo la mensajeria.
        kafka.send(aviso).get();
        kafka.send(aviso).get();
    }

    /**
     * El que la freno. Se espera: el primer aviso sale con el control de alta, antes de cribarla. Y no sirve cualquiera: el
     * recorrido puede haberla alcanzado antes, y ese cribado solo cuenta.
     */
    private static UUID cribadoQueFreno(UUID persona) {
        var origen = new java.util.concurrent.atomic.AtomicReference<UUID>();
        Espera.hasta(PLAZO, CADA, "el freno por la coincidencia", () -> {
            dslFixtura
                    .fetchOptional(
                            "SELECT origen_id FROM cumplimiento.freno_de_salidas WHERE usuario_id = ? AND causa = 'COINCIDENCIA'",
                            persona)
                    .ifPresent(f -> origen.set(f.get(0, UUID.class)));
            return origen.get() != null;
        });
        return origen.get();
    }

    @Test
    @DisplayName(
            "quien esta limpia queda habilitada sola; quien coincide, recien cuando una la descarta y otra la libera")
    void delAltaALaLiberacion() throws Exception {
        UUID limpia = persona("Otra Persona Distinta", "7654321 SC");
        UUID coincide = persona("Persona Sintetica Listada", "1234567 LP");
        try (var lector = new KafkaConsumer<String, String>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                BaseDePrueba.kafka().getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "prueba-" + UUID.randomUUID(),
                // El topico nace con el primer aviso, despues que este lector.
                ConsumerConfig.METADATA_MAX_AGE_CONFIG,
                "500",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class))) {
            lector.subscribe(List.of("aportaya.cumplimiento.salidas_actualizadas"));
            var leidos = new ArrayList<JsonNode>();

            identidadAprobada(limpia);
            identidadAprobada(coincide);
            esperar(lector, leidos, limpia, List.of(false, true));
            esperar(lector, leidos, coincide, List.of(false));

            UUID cribado = cribadoQueFreno(coincide);
            resolucion.ejecutar(cribado, "DESCARTADA", "homonimo verificado", "Consulta sintetica", oficial(usuario()));
            assertThat(de(leidos, coincide)).as("descartar no alcanza").containsExactly(false);
            liberacion.ejecutar(cribado, "homonimo verificado", oficial(usuario()));
            esperar(lector, leidos, coincide, List.of(false, true));

            assertThat(leidos).allSatisfy(c -> assertThat(c.fieldNames())
                    .toIterable()
                    .containsExactlyInAnyOrder("usuarioId", "habilitadas", "decididaEn"));
        }
    }

    /** Por la hora de la decision, como los ordenan quienes escuchan: la mensajeria puede entregarlos al reves. */
    private static List<Boolean> de(List<JsonNode> leidos, UUID persona) {
        return leidos.stream()
                .filter(c -> persona.toString().equals(c.get("usuarioId").asText()))
                .sorted(Comparator.comparing(
                        c -> OffsetDateTime.parse(c.get("decididaEn").asText())))
                .map(c -> c.get("habilitadas").asBoolean())
                .toList();
    }

    private static void esperar(
            KafkaConsumer<String, String> lector, List<JsonNode> leidos, UUID persona, List<Boolean> hasta) {
        Espera.hasta(PLAZO, CADA, "los avisos de esa persona", () -> {
            for (var r : lector.poll(Duration.ofMillis(200))) {
                try {
                    leidos.add(JSON.readTree(r.value()));
                } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                    throw new IllegalStateException(e);
                }
            }
            return de(leidos, persona).equals(hasta);
        });
    }
}
