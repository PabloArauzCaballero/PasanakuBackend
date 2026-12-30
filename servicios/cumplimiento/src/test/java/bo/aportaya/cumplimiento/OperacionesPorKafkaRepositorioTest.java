package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.mensajeria.Relevo;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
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
 * CU-41 y CU-42 de punta a punta: bandeja de salida del libro → Kafka REAL → este servicio entero, con su rol de base y
 * RLS → registro.
 *
 * <p>Lo que es doble (regla 65): el servidor HTTP del libro, que responde el contrato 3.28.0. La fila de la bandeja se
 * inserta con la forma del pacto que comprueba {@code OperacionesConfirmadasRepositorioTest} del lado productor.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext
class OperacionesPorKafkaRepositorioTest extends BaseDeCumplimiento {

    private static final Duration PLAZO = Duration.ofSeconds(40);
    private static final Duration CADA = Duration.ofMillis(200);
    private static final String TOPICO = "aportaya.nucleo_financiero.transaccion_aplicada";
    private static final OffsetDateTime CUANDO =
            OffsetDateTime.of(LocalDate.of(2026, 11, 10).atTime(16, 0), ZoneOffset.UTC);

    private static final ConcurrentHashMap<UUID, Fila> LIBRO = new ConcurrentHashMap<>();
    private static HttpServer servidor;
    private static volatile boolean caido;

    private record Fila(UUID id, long secuencia, UUID titular, String monto, OffsetDateTime cuando) {
        String json() {
            return """
                    {"transaccionId":"%s","secuencia":%d,"tipo":"RECARGA","titularId":"%s",
                     "monto":{"monto":"%s","moneda":"USD"},"ocurridaEn":"%s"}
                    """
                    .formatted(id, secuencia, titular, monto, cuando);
        }
    }

    @TestConfiguration
    static class Credencial {
        @Bean
        @Primary
        CredencialDeServicio credencialFija() {
            return CredencialDeServicio.fija("token-de-prueba");
        }
    }

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/billetera/", OperacionesPorKafkaRepositorioTest::responder);
        servidor.start();
        SemillaDeUmbrales.encenderLosDelMotor();
        var base = BaseDePrueba.contenedor();
        String url = base.getJdbcUrl();
        String comoServicio = url + (url.contains("?") ? "&" : "?") + "options=-c%20role=svc_cumplimiento";
        registro.add("spring.datasource.url", () -> comoServicio);
        registro.add("spring.datasource.username", base::getUsername);
        registro.add("spring.datasource.password", base::getPassword);
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add(
                "aportaya.servicios.nucleo-financiero",
                () -> "http://127.0.0.1:" + servidor.getAddress().getPort());
        registro.add("cumplimiento.umbrales-uif.cada", () -> "PT2S");
        registro.add("aportaya.kafka.reintentos.espera-inicial", () -> "PT0.2S");
        registro.add("CUMPLIMIENTO_SERVICIO_CLAVE", () -> "");
        registro.add("CRIBADO_HUELLA_CLAVE", () -> "");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private org.springframework.kafka.config.KafkaListenerEndpointRegistry oyentes;

    private UUID usuario;
    private UUID cuenta;

    @BeforeEach
    void persona() {
        caido = false;
        usuario = fixtura.usuario();
        cuenta = uif.cuentaBilletera(usuario, "USD");
    }

    @AfterAll
    static void apagar() {
        servidor.stop(0);
        SemillaDeUmbrales.apagar();
    }

    @Test
    @DisplayName(
            "la operacion que alcanza el umbral llega por Kafka y queda registrada una vez, aunque se repita el aviso")
    void porKafkaYRepetido() throws Exception {
        UUID primera = confirmar("600.00", 0);
        UUID segunda = confirmar("600.00", 1);
        UUID eventoPrimera = enviar(primera);
        UUID eventoSegunda = enviar(segunda);
        Espera.hasta(
                PLAZO, CADA, "el registro de la segunda", () -> registradas().equals(List.of(segunda)));
        Espera.hasta(PLAZO, CADA, "los dos avisos consumidos", () -> consumidos(eventoPrimera, eventoSegunda) == 2);

        // El mismo evento, otra vez por la red; el de una tercera operacion marca que ya se proceso.
        var repetido = new ProducerRecord<String, String>(TOPICO, "{\"transaccionId\":\"" + segunda + "\"}");
        repetido.headers().add("event_id", eventoSegunda.toString().getBytes(StandardCharsets.UTF_8));
        repetido.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        kafka.send(repetido).get();
        UUID marca = enviar(confirmar("10.00", 1));
        Espera.hasta(PLAZO, CADA, "la marca consumida", () -> consumidos(marca, marca) == 1);
        assertThat(registradas()).containsExactly(segunda);
        assertThat(consumidos(eventoSegunda, eventoSegunda)).isEqualTo(1);
        // Un repetido se descarta, no falla: nada de esto puede ir a la cola muerta.
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.evento_dominio WHERE payload::text LIKE ?",
                        "%" + usuario + "%"))
                .isZero();
    }

    @Test
    @DisplayName("caida y puesta al dia: con el libro caido no se pierde, y una operacion sin aviso se recupera sola")
    void caidaYRecuperacion() {
        caido = true;
        UUID conAviso = confirmar("1500.00", 0);
        enviar(conAviso);
        UUID sinAviso = confirmar("1700.00", 5);
        assertThat(registradas()).isEmpty();
        caido = false;
        Espera.hasta(PLAZO, CADA, "las dos registradas", () -> registradas().equals(List.of(conAviso, sinAviso)));
    }

    @Test
    @DisplayName(
            "el servicio apagado mientras se opera: al encenderlo toma lo que espero en Kafka, todo y una sola vez")
    void apagadoYEncendido() {
        oyentes.stop();
        try {
            // Veinte operaciones de 250 en veinte dias distintos no alcanzan nada; ocho del mismo dia, dos registros.
            for (int dia = 20; dia < 40; dia++) {
                enviar(confirmar("250.00", dia * 5));
            }
            for (int i = 0; i < 8; i++) {
                enviar(confirmar("250.00", 0));
            }
            assertThat(oyentes.isRunning()).isFalse();
        } finally {
            oyentes.start();
        }
        Espera.hasta(PLAZO, CADA, "todas medidas", () -> medidas() == 28);
        assertThat(registradas()).hasSize(2);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.fn_uif_formularios_faltantes(?::date, ?::date)",
                        CUANDO.toLocalDate().minusDays(5),
                        CUANDO.toLocalDate().plusDays(300)))
                .isZero();
    }

    private int medidas() {
        return contar(
                "SELECT count(*)::int FROM cumplimiento.operacion_evaluada_uif WHERE usuario_id = ? AND estado = 'EVALUADA'",
                usuario);
    }

    private UUID confirmar(String monto, int dia) {
        var cuando = CUANDO.plusDays(dia);
        UUID id = uif.transaccionAplicada(cuenta, monto, "USD", "RECARGA", cuando);
        long secuencia = dslFixtura
                .fetchOne("SELECT secuencia FROM nucleo_financiero.transaccion_billetera WHERE id = ?", id)
                .get(0, Long.class);
        LIBRO.put(id, new Fila(id, secuencia, usuario, monto, cuando));
        return id;
    }

    /** Lo que escribe el libro en su bandeja de salida, y el relevo de la plataforma hacia Kafka. */
    private UUID enviar(UUID transaccion) {
        UUID evento = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.evento_dominio
                    (id, tipo, agregado, agregado_id, payload, correlation_id, estado, intentos)
                VALUES (?, 'nucleo_financiero.transaccion_aplicada', 'transaccion_billetera', ?, ?::jsonb,
                        gen_random_uuid(), 'PENDIENTE', 0)
                """,
                evento,
                transaccion,
                "{\"transaccionId\":\"" + transaccion + "\"}");
        var relevo = new Relevo(
                "nucleo_financiero",
                dslFixtura,
                kafka,
                new SimpleMeterRegistry(),
                10,
                Duration.ofSeconds(1),
                Duration.ofMinutes(5),
                Duration.ofSeconds(10));
        Espera.hasta(PLAZO, CADA, "el evento publicado", () -> {
            relevo.relevar();
            return contar(
                            "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE id = ? AND estado = 'PUBLICADO'",
                            evento)
                    == 1;
        });
        return evento;
    }

    private List<UUID> registradas() {
        return dslFixtura
                .fetch(
                        """
                        SELECT transaccion_id FROM cumplimiento.registro_operacion_relevante
                         WHERE usuario_id = ? AND formulario = 'PCC-01' ORDER BY fecha_operacion
                        """,
                        usuario)
                .getValues(0, UUID.class);
    }

    private int consumidos(UUID uno, UUID otro) {
        return contar("SELECT count(*)::int FROM cumplimiento.evento_consumido WHERE id_evento IN (?, ?)", uno, otro);
    }

    private static void responder(HttpExchange intercambio) throws IOException {
        String ruta = intercambio.getRequestURI().getPath();
        String[] partes = ruta.split("/");
        String cuerpo;
        int estado = 200;
        if (caido) {
            estado = 503;
            cuerpo = "{}";
        } else if (ruta.startsWith("/billetera/personas/")) {
            cuerpo = pagina(intercambio, UUID.fromString(partes[3]));
        } else if (partes.length == 4) {
            Fila fila = LIBRO.get(UUID.fromString(partes[3]));
            estado = fila == null ? 404 : 200;
            cuerpo = fila == null ? "{}" : fila.json();
        } else {
            cuerpo = pagina(intercambio, null);
        }
        byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
        intercambio.getResponseHeaders().add("Content-Type", "application/json");
        intercambio.sendResponseHeaders(estado, bytes.length);
        intercambio.getResponseBody().write(bytes);
        intercambio.close();
    }

    private static String pagina(HttpExchange intercambio, UUID titular) {
        String consulta = intercambio.getRequestURI().getQuery();
        long tras = Long.parseLong(consulta.replaceAll(".*despuesDe=(\\d+).*", "$1"));
        return LIBRO.values().stream()
                .filter(f -> titular == null || f.titular().equals(titular))
                .filter(f -> f.secuencia() > tras)
                .sorted(Comparator.comparingLong(Fila::secuencia))
                .map(Fila::json)
                .collect(Collectors.joining(",", "{\"operaciones\":[", "]}"));
    }
}
