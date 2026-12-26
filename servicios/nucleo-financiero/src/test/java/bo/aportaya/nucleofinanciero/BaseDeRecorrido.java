package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import bo.aportaya.plataforma.web.seguridad.RevocacionDeSesion;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * El servicio escuchando en un puerto, con PostgreSQL y Kafka reales, el rol {@code svc_nucleo_financiero} y tokens firmados
 * que valida su decodificador. El proveedor de recargas es el proceso de {@code herramientas/proveedor_simulado}.
 *
 * <p>Dobles declarados (regla 65): {@code identidad} ({@code EmisorDeEvidenciaDePrueba}: firma tokens y publica su JWKS),
 * {@code grupos} y {@code tarifas} ({@link OtrosServicios}), y el banco, que no existe todavia.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_nucleo_financiero",
            "aportaya.ambiente=simulado",
            "aportaya.recarga.qr.modo=proveedor",
            "aportaya.proveedor.modo=simulado",
            // En las pruebas el relevo viene apagado (SinRelevoEnPruebas); aca es parte de lo que se prueba.
            "aportaya.outbox.habilitado=true",
            "aportaya.outbox.intervalo=PT0.2S"
        })
@DirtiesContext
abstract class BaseDeRecorrido extends BaseConRolReal {

    protected static ProveedorPythonLocal proveedor;

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @LocalServerPort
    private int puerto;

    @Autowired
    private ListaDeRevocaciones lista;

    /** El registro lee {@code broker} recien al armar el contexto, que es despues de esto. */
    @DynamicPropertySource
    static void brokerYProveedor(DynamicPropertyRegistry registro) throws Exception {
        broker = BaseDePrueba.kafka().getBootstrapServers();
        // El tema de sesiones cerradas lo crea el despliegue de identidad: sin el, el servicio no acepta ningun token.
        try (var admin = Admin.create(Map.<String, Object>of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, broker))) {
            admin.createTopics(List.of(new NewTopic(RevocacionDeSesion.TEMA, 1, (short) 1)))
                    .all()
                    .get(30, TimeUnit.SECONDS);
        }
        proveedor = new ProveedorPythonLocal(Files.createTempDirectory("proveedor-recorrido"));
        proveedor.arrancar();
        registro.add("aportaya.proveedor.url", () -> proveedor.url().toString());
        registro.add("aportaya.proveedor.api-key", () -> proveedor.apiKey);
        registro.add("aportaya.proveedor.firma-secreto", () -> proveedor.firma);
    }

    @AfterAll
    static void apagar() {
        proveedor.close();
        broker = "localhost:9092";
    }

    /** Una persona con su billetera en cero: todo lo que tenga despues entro por el recorrido. */
    protected record Persona(UUID usuario, UUID billetera) {}

    protected Persona persona() {
        UUID usuario = fixtura.usuario();
        return new Persona(usuario, fixtura.billetera(usuario, "ESTANDAR", BigDecimal.ZERO));
    }

    /** Hasta que lee la lista de sesiones cerradas, el servicio rechaza todo token (ADR-030). */
    protected void listoParaAtender() {
        Espera.hasta(
                Duration.ofSeconds(60),
                Duration.ofMillis(200),
                "la lista de sesiones cerradas al dia",
                lista::estaAlDia);
    }

    protected Http postear(UUID quien, String permiso, String ruta, UUID clave, String cuerpo) {
        return mandar(con(quien, permiso, ruta)
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", clave.toString())
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo)));
    }

    protected String saldoQueVe(Persona p) {
        var r = mandar(con(p.usuario(), "BILLETERA_VER", "/billetera/" + p.billetera() + "/saldo"));
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        return r.json().path("disponible").path("monto").asText() + "/"
                + r.json().path("retenido").path("monto").asText();
    }

    private HttpRequest.Builder con(UUID quien, String permiso, String ruta) {
        String rol = permiso.startsWith("BILLETERA_") ? "PARTICIPANTE" : "BACKOFFICE";
        return HttpRequest.newBuilder(uri(ruta))
                .header("Authorization", "Bearer " + identidad.deAcceso(quien, rol, permiso));
    }

    private URI uri(String ruta) {
        return URI.create("http://127.0.0.1:" + puerto + ruta);
    }

    private static Http mandar(HttpRequest.Builder pedido) {
        try {
            var r = HTTP.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
            return new Http(r.statusCode(), r.body());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** La confirmacion de una transferencia, ligada a su origen, destino, importe y clave. */
    protected String segundoFactor(Persona de, Persona a, String monto, UUID clave) {
        var ligadura = new LigaduraDeRetiro(
                Proposito.TRANSFERENCIA,
                de.billetera(),
                DestinoDeConfirmacion.deTransferencia(a.billetera()),
                EscenarioDeRetiro.bob(monto),
                clave.toString());
        return identidad.ligada("TRANSFERENCIA", de.usuario(), UUID.randomUUID(), ligadura.huella());
    }

    /** Lo que el mayor dice que se les debe a los usuarios. */
    protected BigDecimal saldoDeUsuariosEnElMayor() {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT COALESCE(SUM(m.haber - m.debe), 0)
                          FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE c.codigo = ?
                        """,
                        FixturaDeEspejo.actual().codigoSaldoUsuarios())
                .get(0, BigDecimal.class);
    }

    protected int transacciones(Persona p) {
        return contar(
                "SELECT count(DISTINCT transaccion_id)::int FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = ?",
                p.billetera());
    }

    /** Todo lo que el servicio publico, leido de Kafka de punta a punta, cuando ya no le queda nada por publicar. */
    protected List<ConsumerRecord<String, String>> publicados() {
        Espera.hasta(
                Duration.ofSeconds(60),
                Duration.ofMillis(200),
                "el outbox publicado entero",
                () -> contar("SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE estado <> 'PUBLICADO'")
                        == 0);
        List<ConsumerRecord<String, String>> leidos = new ArrayList<>();
        try (var consumidor = new KafkaConsumer<>(
                Map.<String, Object>of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker),
                new StringDeserializer(),
                new StringDeserializer())) {
            var particiones = consumidor.listTopics().entrySet().stream()
                    .filter(tema -> tema.getKey().startsWith("aportaya.nucleo_financiero."))
                    .flatMap(tema -> tema.getValue().stream())
                    .map(p -> new TopicPartition(p.topic(), p.partition()))
                    .toList();
            consumidor.assign(particiones);
            consumidor.seekToBeginning(particiones);
            var hasta = consumidor.endOffsets(particiones);
            Espera.hasta(Duration.ofSeconds(60), Duration.ZERO, "leer los temas hasta el final", () -> {
                consumidor.poll(Duration.ofMillis(200)).forEach(leidos::add);
                return particiones.stream().allMatch(p -> consumidor.position(p) >= hasta.get(p));
            });
        }
        return leidos;
    }

    protected static long veces(List<ConsumerRecord<String, String>> publicados, String evento, UUID transaccion) {
        return publicados.stream()
                .filter(r -> r.topic().equals("aportaya.nucleo_financiero." + evento))
                .filter(r -> transaccion.toString().equals(r.key()) || r.value().contains(transaccion.toString()))
                .count();
    }
}
