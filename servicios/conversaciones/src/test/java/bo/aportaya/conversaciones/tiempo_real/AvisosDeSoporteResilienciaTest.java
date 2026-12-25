package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte.Novedad;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionEnVivo;
import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.conversaciones.infraestructura.soporte.HistorialDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.ConsumidorDeTicketsActualizadosKafka;
import bo.aportaya.conversaciones.web.tiempo_real.SocketsDeSoporte;
import bo.aportaya.plataforma.mensajeria.Relevo;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.JsonNode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * ADR-075 §3 · los avisos de soporte con dos replicas, sockets y Kafka REALES: quien recibe que, sin contenido y sin
 * mezclarse con el chat. Datos SINTETICOS.
 */
class AvisosDeSoporteResilienciaTest extends BaseDeTiempoReal {

    private static final String TEMA = "aportaya.conversaciones.ticket_actualizado";
    private static final Duration ESPERA = Duration.ofSeconds(20);
    private static final Duration SILENCIO = Duration.ofMillis(700);
    private static ServidorDeSocket replicaA;
    private static ServidorDeSocket replicaB;

    @TestConfiguration(proxyBeanMethods = false)
    @ImportAutoConfiguration(KafkaAutoConfiguration.class)
    @Import({ConsumidorDeTicketsActualizadosKafka.class, SocketsDeSoporte.class})
    static class ConSoporte {}

    @BeforeAll
    static void levantar() throws Exception {
        String servidores = BaseDePrueba.kafka().getBootstrapServers();
        try (var admin = AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, servidores))) {
            if (!admin.listTopics().names().get().contains(TEMA)) {
                admin.createTopics(List.of(new NewTopic(TEMA, 3, (short) 1)))
                        .all()
                        .get();
            }
        }
        replicaA = replica(servidores, "SA");
        replicaB = replica(servidores, "SB");
    }

    @AfterAll
    static void bajar() {
        replicaA.close();
        replicaB.close();
    }

    private static ServidorDeSocket replica(String servidores, String nombre) throws Exception {
        var r = ServidorDeSocket.levantar(
                Map.of(
                        "spring.kafka.bootstrap-servers",
                        servidores,
                        "aportaya.conversaciones.tiempo-real.instancia",
                        nombre + "-" + UUID.randomUUID()),
                ConSoporte.class);
        var registro = r.bean(KafkaListenerEndpointRegistry.class);
        long limite = System.nanoTime() + ESPERA.toNanos();
        while (registro.getListenerContainers().stream()
                .anyMatch(c -> c.getAssignedPartitions() == null
                        || c.getAssignedPartitions().isEmpty())) {
            assertThat(System.nanoTime()).as("el consumidor recibe particiones").isLessThan(limite);
            Thread.sleep(100);
        }
        return r;
    }

    private static ClienteDeSocket conectado(ServidorDeSocket r, UUID quien, AmbitoDeBoleto ambito) throws Exception {
        String boleto = r.bean(CU153EmitirBoleto.class)
                .emitir(contextoDe(quien), UUID.randomUUID(), ambito)
                .boleto();
        var c = ClienteDeSocket.conectar(r.puerto(), "aportaya.chat.v1");
        c.mandar(Map.of("tipo", "autenticar", "boleto", boleto));
        c.esperar("listo", ESPERA);
        return c;
    }

    @Test
    @DisplayName("la persona recibe lo visible, los operadores todo, y nadie mas nada; ningun aviso lleva contenido")
    void quienRecibeQue() throws Exception {
        UUID persona = fixtura.usuario();
        UUID ticket = UUID.randomUUID();
        try (var deLaPersona = conectado(replicaA, persona, AmbitoDeBoleto.SOPORTE_PERSONA);
                var deOtra = conectado(replicaA, fixtura.usuario(), AmbitoDeBoleto.SOPORTE_PERSONA);
                var operador = conectado(replicaA, fixtura.usuario(), AmbitoDeBoleto.SOPORTE_OPERADOR);
                var operadorEsLaPersona = conectado(replicaA, persona, AmbitoDeBoleto.SOPORTE_OPERADOR);
                var soloChat = conectado(replicaA, persona, AmbitoDeBoleto.CHAT)) {
            var difusion = replicaA.bean(DifusionDeSoporte.class);
            difusion.alActualizarse(new Novedad(ticket, persona, 2, 5, true));
            difusion.alActualizarse(new Novedad(ticket, persona, 2, 5, true));

            JsonNode visto = deLaPersona.esperar("novedad_soporte", ESPERA);
            assertThat(visto.toString())
                    .isEqualTo("{\"tipo\":\"novedad_soporte\",\"ticketId\":\"" + ticket + "\",\"secuencia\":2}");
            assertThat(operador.esperar("novedad_soporte", ESPERA)
                            .get("version")
                            .asLong())
                    .isEqualTo(5);

            difusion.alActualizarse(new Novedad(ticket, persona, 2, 6, false));
            assertThat(operador.esperar("novedad_soporte", ESPERA)
                            .get("version")
                            .asLong())
                    .isEqualTo(6);
            assertThat(deLaPersona.marcosEn("novedad_soporte", SILENCIO))
                    .as("ni el repetido ni la nota")
                    .isZero();
            assertThat(deOtra.marcosEn("novedad_soporte", SILENCIO)).isZero();
            assertThat(operadorEsLaPersona.marcosEn("novedad_soporte", SILENCIO))
                    .isZero();
            assertThat(soloChat.marcosEn("novedad_soporte", SILENCIO)).isZero();
        }
    }

    @Test
    @DisplayName("una conexion de soporte no abre el chat: ni recibe eventos de su conversacion ni puede escribir")
    void noAbreElChat() throws Exception {
        UUID persona = fixtura.usuario();
        UUID miembro = fixtura.usuario();
        UUID socio = UUID.randomUUID();
        fixtura.miembro(socio, miembro, "ATENCION", true);
        UUID conversacion = fixtura.conversacion(persona, socio, miembro);
        try (var c = conectado(replicaA, persona, AmbitoDeBoleto.SOPORTE_PERSONA)) {
            replicaA.bean(DifusionEnVivo.class).alPublicarse(conversacion, 1, persona, socio);
            assertThat(c.eventosEn(SILENCIO)).isZero();
            c.mandar(BaseDeSocket.enviar(conversacion, UUID.randomUUID(), "hola"));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-01");
        }
    }

    @Test
    @DisplayName("concurrencia: lo que cambia en una replica avisa por Kafka al socket conectado en la otra")
    void entreReplicas() throws Exception {
        UUID persona = fixtura.usuario();
        UUID ticket = UUID.randomUUID();
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafka = replicaA.bean(KafkaTemplate.class);
        var relevo = new Relevo(
                "conversaciones",
                dslFixtura,
                kafka,
                new SimpleMeterRegistry(),
                10,
                Duration.ofMillis(200),
                Duration.ofSeconds(2),
                Duration.ofSeconds(3));
        try (var enB = conectado(replicaB, persona, AmbitoDeBoleto.SOPORTE_PERSONA)) {
            enTransaccion(() -> {
                new HistorialDelTicketRepositorio()
                        .publicar(
                                dsl,
                                ticket,
                                persona,
                                3,
                                9,
                                "MENSAJE",
                                true,
                                OffsetDateTime.now(ZoneOffset.UTC),
                                UUID.randomUUID());
                return null;
            });
            // La base es compartida con las demas pruebas y el relevo va por tandas: se releva hasta que salga ESTE
            // evento, como hace en produccion cada segundo.
            long limite = System.nanoTime() + ESPERA.toNanos();
            while (contar(
                            "SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ? AND estado = 'PUBLICADO'",
                            ticket)
                    == 0) {
                assertThat(System.nanoTime()).as("el relevo publica el evento").isLessThan(limite);
                relevo.relevar();
            }
            JsonNode aviso = enB.esperar("novedad_soporte", ESPERA);
            assertThat(aviso.get("ticketId").asText()).isEqualTo(ticket.toString());
            assertThat(aviso.has("version")).isFalse();
        }
    }
}
