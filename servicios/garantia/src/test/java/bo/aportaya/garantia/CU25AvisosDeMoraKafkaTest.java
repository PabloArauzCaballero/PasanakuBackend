package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.consumo.ConsumidorDeCuotasEnMoraKafka;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.ConfiguracionMensajeria;
import bo.aportaya.plataforma.pruebas.KafkaDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.javacrumbs.shedlock.core.LockProvider;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.kafka.KafkaContainer;

/**
 * R-GAR-31 · los avisos de mora por Kafka y PostgreSQL reales: repetidos, fuera de orden y los que quedaron en el topico durante
 * el despliegue, cuando la version anterior ya habia leido algunos con su propio grupo de consumo.
 */
@Timeout(value = 240, unit = TimeUnit.SECONDS)
class CU25AvisosDeMoraKafkaTest extends BaseDeAvisoDeMora {

    private static final String TEMA = "aportaya.aportes.cuota_en_mora";
    private static final String GRUPO = "garantia-avisos-de-mora";
    private static KafkaContainer broker;

    @BeforeAll
    @Timeout(value = 180, unit = TimeUnit.SECONDS)
    static void arrancar() {
        broker = new KafkaDePrueba("apache/kafka:3.8.1");
        broker.start();
    }

    @AfterAll
    static void bajar() {
        broker.stop();
    }

    private static void publicar(CuotaEnMora c) throws Exception {
        Map<String, Object> como = Map.of(
                "bootstrap.servers", broker.getBootstrapServers(),
                "key.serializer", StringSerializer.class,
                "value.serializer", StringSerializer.class);
        String cuerpo =
                """
                {"obligacionId":"%s","grupoId":"%s","periodoId":"%s","cupoId":"%s","participanteId":"%s",
                 "montoPendiente":"500.00","moneda":"BOB","diasMora":1}
                """
                        .formatted(c.obligacionId(), c.grupoId(), c.periodoId(), c.cupoId(), c.participanteId());
        var r = new ProducerRecord<String, String>(TEMA, c.obligacionId().toString(), cuerpo);
        cabecera(r, "event_id", c.eventoId().toString());
        cabecera(r, "correlation_id", c.correlationId().toString());
        cabecera(r, "occurred_at", c.avisadaEn().toString());
        try (var productor = new KafkaProducer<String, String>(como)) {
            productor.send(r).get(30, TimeUnit.SECONDS);
        }
    }

    private static void cabecera(ProducerRecord<String, String> r, String nombre, String valor) {
        r.headers().add(nombre, valor.getBytes(StandardCharsets.UTF_8));
    }

    /** El consumidor del servicio, con su grupo y su arranque reales, hasta que leyo todo lo publicado. */
    private void consumirTodo(Caso c, ObligacionesEnMora aportes) {
        ExpedientePorCuotaEnMora proceso = servicio(c, aportes, Reloj.delSistema());
        new ApplicationContextRunner()
                .withInitializer(
                        x -> x.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, ConfiguracionMensajeria.class))
                .withBean(LockProvider.class, () -> configuracion -> Optional.empty())
                .withBean(ExpedientePorCuotaEnMora.class, () -> proceso)
                .withUserConfiguration(ConsumidorDeCuotasEnMoraKafka.class)
                .withPropertyValues(
                        "spring.application.name=garantia",
                        "spring.kafka.bootstrap-servers=" + broker.getBootstrapServers(),
                        "aportaya.esquema=garantia",
                        "aportaya.outbox.habilitado=false",
                        "aportaya.garantia.expediente-automatico.habilitado=true")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    esperarSinAtraso();
                });
    }

    private static void esperarSinAtraso() throws Exception {
        long limite = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        var particion = new TopicPartition(TEMA, 0);
        try (var admin = AdminClient.create(Map.of("bootstrap.servers", broker.getBootstrapServers()))) {
            while (System.nanoTime() < limite) {
                long fin = admin.listOffsets(Map.of(particion, OffsetSpec.latest()))
                        .partitionResult(particion)
                        .get(30, TimeUnit.SECONDS)
                        .offset();
                var leido = admin.listConsumerGroupOffsets(GRUPO)
                        .partitionsToOffsetAndMetadata()
                        .get(30, TimeUnit.SECONDS)
                        .get(particion);
                if (leido != null && leido.offset() >= fin) {
                    return;
                }
                TimeUnit.MILLISECONDS.sleep(200);
            }
        }
        throw new AssertionError("el consumidor no termino de leer el topico");
    }

    @Test
    @DisplayName(
            "evento duplicado: el mismo aviso tres veces y otro anterior que llega tarde dejan un expediente y un aviso")
    void repetidosYFueraDeOrden() throws Exception {
        var c = caso();
        var nuevo = cuota(c, UUID.randomUUID());
        var viejo = new CuotaEnMora(
                UUID.randomUUID(),
                UUID.randomUUID(),
                nuevo.obligacionId(),
                nuevo.grupoId(),
                nuevo.periodoId(),
                nuevo.cupoId(),
                nuevo.participanteId(),
                nuevo.montoPendiente(),
                1,
                nuevo.avisadaEn().minusDays(2));
        publicar(nuevo);
        publicar(nuevo);
        publicar(viejo);
        publicar(nuevo);

        consumirTodo(c, seDebe(nuevo));

        assertThat(expedientes(nuevo.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
        assertThat(anulados(nuevo)).isZero();
    }

    @Test
    @DisplayName(
            "evento duplicado: en el despliegue no se repite lo que resolvio la version anterior, y lo que dejo sin resolver se recupera")
    void enVueloDuranteElDespliegue() throws Exception {
        var c = caso();
        var resuelta = cuota(c, UUID.randomUUID());
        var otro = caso();
        var perdida = cuota(otro, UUID.randomUUID());
        publicar(resuelta);
        publicar(perdida);
        // La version anterior marcaba el mensaje al resolverlo y no tenia cola; el que agoto sus reintentos no tiene
        // marca.
        dslFixtura.execute(
                "INSERT INTO garantia.evento_consumido (id_evento, consumidor) VALUES (?, ?)",
                resuelta.eventoId(),
                AperturaAutomaticaDelExpediente.CONSUMIDOR);

        consumirTodo(otro, id -> {
            assertThat(id).as("la resuelta no se vuelve a preguntar").isNotEqualTo(resuelta.obligacionId());
            return seDebe(perdida).de(id);
        });

        assertThat(expedientes(resuelta.obligacionId())).isZero();
        assertThat(avisos(c.usuario())).isZero();
        assertThat(expedientes(perdida.obligacionId())).isEqualTo(1);
        assertThat(avisos(otro.usuario())).isEqualTo(1);
    }
}
