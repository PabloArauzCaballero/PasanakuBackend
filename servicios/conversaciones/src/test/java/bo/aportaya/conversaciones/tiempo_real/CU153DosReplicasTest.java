package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.ConsumidorDeEventosPublicadosKafka;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Relevo;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.JsonNode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.DockerClientFactory;

/**
 * CU-153 · fan-out entre replicas con Kafka REAL (Testcontainers) y dos replicas del canal en vivo levantadas de
 * verdad, cada una con su grupo {@code conversaciones-tiempo-real-<instancia>}. El relevo del outbox es el real de
 * {@code comun-mensajeria}, disparado por la prueba con su intervalo de produccion (PT1S). L1 es DOBLE DECLARADO
 * ({@link DoblesDeL1}). Datos SINTETICOS.
 */
class CU153DosReplicasTest extends BaseDeTiempoReal {

    private static final Duration ESPERA = Duration.ofSeconds(20);
    private static ServidorDeSocket replicaA;
    private static ServidorDeSocket replicaB;
    private static Relevo relevo;
    private static ScheduledExecutorService latido;

    private UUID cliente;
    private UUID miembro;
    private UUID conversacion;

    @TestConfiguration(proxyBeanMethods = false)
    @ImportAutoConfiguration(KafkaAutoConfiguration.class)
    @Import(ConsumidorDeEventosPublicadosKafka.class)
    static class ConKafka {}

    @BeforeAll
    static void levantar() throws Exception {
        String servidores = BaseDePrueba.kafka().getBootstrapServers();
        apartarEventosAjenos();
        Properties admin = new Properties();
        admin.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, servidores);
        try (AdminClient cliente = AdminClient.create(admin)) {
            if (!cliente.listTopics().names().get().contains("aportaya.conversaciones.evento_publicado")) {
                cliente.createTopics(List.of(new NewTopic("aportaya.conversaciones.evento_publicado", 3, (short) 1)))
                        .all()
                        .get();
            }
        }
        replicaA = replica(servidores, "A");
        replicaB = replica(servidores, "B");
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafka = replicaA.bean(KafkaTemplate.class);
        relevo = new Relevo(
                "conversaciones",
                dslFixtura,
                kafka,
                new SimpleMeterRegistry(),
                10,
                Duration.ofMillis(200),
                Duration.ofSeconds(2),
                Duration.ofSeconds(3));
        esperarAsignacion(replicaA);
        esperarAsignacion(replicaB);
        latido = Executors.newSingleThreadScheduledExecutor();
        // El @Scheduled(fixedDelay = aportaya.outbox.intervalo = PT1S) del relevo de produccion.
        latido.scheduleWithFixedDelay(
                () -> {
                    try {
                        relevo.relevar();
                    } catch (RuntimeException ignorado) {
                        // Kafka pausado a proposito: el relevo marca el fallo y reintenta con backoff.
                    }
                },
                0,
                1,
                TimeUnit.SECONDS);
    }

    private static ServidorDeSocket replica(String servidores, String nombre) {
        return ServidorDeSocket.levantar(
                Map.of(
                        "spring.kafka.bootstrap-servers",
                        servidores,
                        "aportaya.conversaciones.tiempo-real.instancia",
                        nombre + "-" + UUID.randomUUID(),
                        "spring.application.name",
                        "conversaciones"),
                ConKafka.class);
    }

    private static void esperarAsignacion(ServidorDeSocket replica) throws InterruptedException {
        var registro = replica.bean(KafkaListenerEndpointRegistry.class);
        long limite = System.nanoTime() + ESPERA.toNanos();
        while (System.nanoTime() < limite) {
            boolean asignado = registro.getListenerContainers().stream()
                    .allMatch(c -> c.getAssignedPartitions() != null
                            && !c.getAssignedPartitions().isEmpty());
            if (asignado) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("el consumidor del fan-out no recibio particiones");
    }

    @AfterAll
    static void bajar() {
        latido.shutdownNow();
        replicaA.close();
        replicaB.close();
    }

    @BeforeEach
    void preparar() {
        cliente = fixtura.usuario();
        miembro = fixtura.usuario();
        UUID socio = UUID.randomUUID();
        fixtura.miembro(socio, miembro, "ATENCION", true);
        conversacion = fixtura.conversacion(cliente, socio, miembro);
    }

    private ClienteDeSocket conectado(ServidorDeSocket replica, UUID usuario, long version) throws Exception {
        ContextoSesion ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        String boleto = replica.bean(CU153EmitirBoleto.class)
                .emitir(ctx, UUID.randomUUID())
                .boleto();
        var c = ClienteDeSocket.conectar(replica.puerto(), "aportaya.chat.v1");
        c.mandar(Map.of(
                "tipo",
                "autenticar",
                "boleto",
                boleto,
                "reanudar",
                List.of(Map.of("conversacionId", conversacion.toString(), "version", version))));
        c.esperar("listo", ESPERA);
        c.locales.put(conversacion, version);
        return c;
    }

    private Map<String, Object> enviar(int i) {
        return Map.of(
                "tipo",
                "enviar",
                "conversacionId",
                conversacion.toString(),
                "mensaje",
                Map.of("idCliente", UUID.randomUUID().toString(), "tipo", "TEXTO", "texto", "rafaga " + i));
    }

    @Test
    @DisplayName(
            "Concurrencia: dos replicas — un mensaje guardado en la replica A llega al socket conectado en la replica B")
    void deUnaReplicaALaOtra() throws Exception {
        try (var enB = conectado(replicaB, miembro, 0);
                var enA = conectado(replicaA, cliente, 0)) {
            enA.mandar(enviar(1));
            JsonNode ack = enA.esperar("ack", ESPERA);
            JsonNode evento = enB.esperar("evento", ESPERA);
            assertThat(evento.get("version").asLong())
                    .isEqualTo(ack.get("version").asLong());
            assertThat(evento.get("mensajeId").asText())
                    .isEqualTo(ack.get("mensajeId").asText());
            assertThat(evento.get("mensaje").get("esMio").asBoolean()).isFalse();
        }
    }

    @Test
    @DisplayName("Concurrencia: dos replicas — latencia envio→evento con 50 mensajes (p95 medido, relevo PT1S)")
    void latenciaEntreReplicas() throws Exception {
        List<Long> milis = new ArrayList<>();
        try (var enB = conectado(replicaB, miembro, 0);
                var enA = conectado(replicaA, cliente, 0)) {
            for (int i = 0; i < 50; i++) {
                long inicio = System.nanoTime();
                enA.mandar(enviar(i));
                long version = enA.esperar("ack", ESPERA).get("version").asLong();
                enB.esperarVersion(conversacion, version, ESPERA);
                assertThat(enB.locales.get(conversacion)).isEqualTo(version);
                milis.add(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio));
            }
            assertThat(enB.aplicados).hasSize(50);
            assertThat(enB.huecos).isZero();
        }
        Collections.sort(milis);
        long p50 = milis.get(24);
        long p95 = milis.get(47);
        long max = milis.get(49);
        System.out.printf("LATENCIA_ENTRE_REPLICAS n=50 p50=%dms p95=%dms max=%dms%n", p50, p95, max);
        assertThat(p95).isLessThan(5_000);
    }

    @Test
    @DisplayName("Reintento: con Kafka caido el envio se guarda y la reanudacion completa; al volver, no se duplica")
    void kafkaCaido() throws Exception {
        String broker = BaseDePrueba.kafka().getContainerId();
        var docker = DockerClientFactory.instance().client();
        try (var enA = conectado(replicaA, cliente, 0)) {
            docker.pauseContainerCmd(broker).exec();
            try {
                enA.mandar(enviar(1));
                long version = enA.esperar("ack", ESPERA).get("version").asLong();
                assertThat(contar(
                                "SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?",
                                conversacion))
                        .isEqualTo(1);
                try (var enB = conectado(replicaB, miembro, 0)) {
                    // Sin Kafka, el socket de B igual completa desde el feed de la base al reanudar.
                    enB.esperarVersion(conversacion, version, ESPERA);
                    assertThat(enB.aplicados).containsExactly(version);
                    docker.unpauseContainerCmd(broker).exec();
                    // Al volver Kafka, el relevo publica lo pendiente y B no lo duplica.
                    long pendientes = 1;
                    long limite = System.nanoTime() + Duration.ofSeconds(60).toNanos();
                    while (pendientes > 0 && System.nanoTime() < limite) {
                        pendientes = contar(
                                """
                                SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ?
                                AND estado <> 'PUBLICADO'
                                """,
                                conversacion);
                        Thread.sleep(200);
                    }
                    assertThat(pendientes).isZero();
                    assertThat(enB.eventosEn(Duration.ofSeconds(2))).isZero();
                    assertThat(enB.aplicados).containsExactly(version);
                    System.out.printf(
                            "KAFKA_CAIDO guardado=1 reanudacion_aplico=%s duplicados_aplicados=0 publicado_al_volver=true%n",
                            enB.aplicados);
                }
            } finally {
                try {
                    docker.unpauseContainerCmd(broker).exec();
                } catch (RuntimeException yaDespausado) {
                    // ya estaba despausado
                }
            }
        }
    }
}
