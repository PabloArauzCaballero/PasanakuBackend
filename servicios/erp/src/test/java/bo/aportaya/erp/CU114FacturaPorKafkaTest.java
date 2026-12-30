package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.mensajeria.Relevo;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * CU-114 → CU-104 por Kafka: el outbox y el relevo REALES de {@code publicidad} publican la factura en un broker real, y el
 * proceso REAL de erp, con el rol {@code svc_erp}, abre la cuenta por cobrar en PostgreSQL real.
 *
 * <p>La primera factura se publica ANTES de que erp arranque: es el caso de encender el consumidor por primera vez, y de un
 * erp caido mientras publicidad sigue facturando.
 *
 * <p>No cubre el proceso de publicidad: la carga es el ejemplo del pacto, que {@code CU113CU114RolRealTest} verifica del
 * lado del productor.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext
class CU114FacturaPorKafkaTest {

    private static final String TEMA = "aportaya.publicidad.factura_publicidad_generada";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID ANTES_DE_ARRANCAR = UUID.randomUUID();

    private static DSLContext dsl;
    private static KafkaTemplate<String, String> kafka;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_erp");
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("ERP_SERVICIO_CLAVE", () -> "");
        registro.add("ARCHIVOS_URL", () -> "http://localhost:1");
        registro.add("ARCHIVOS_USUARIO", () -> "prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba-sin-almacen");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("ERP_FACTURAS_PUBLICIDAD_HABILITADO", () -> "true");
        registro.add("ERP_FACTURAS_PUBLICIDAD_DIAS_VENCIMIENTO", () -> "15");
        // `auto-offset-reset` NO se fuerza: vale el de application.yml, que es lo que se prueba.
    }

    /** El contexto de Spring se levanta despues de esto: la factura se publica con erp todavia apagado. */
    @BeforeAll
    static void publicarConErpApagado() {
        dsl = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        kafka = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, BaseDePrueba.kafka().getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class)));
        facturar(ANTES_DE_ARRANCAR);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> carga(UUID factura) {
        try {
            Path raiz = Path.of("").toAbsolutePath();
            while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
                raiz = raiz.getParent();
            }
            var ejemplo = (ObjectNode) JSON.readTree(
                            Files.readString(raiz.resolve("contratos/pactos/publicidad-erp-factura-generada.json")))
                    .get("ejemplo");
            ejemplo.put("facturaPublicidadId", factura.toString());
            return JSON.convertValue(ejemplo, Map.class);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Lo que hace publicidad: guarda el hecho en su outbox y su relevo lo publica. */
    private static void facturar(UUID factura) {
        new FixturaDeErp(dsl).facturaDePublicidad(factura, "125.50", "BOB");
        new Outbox("publicidad")
                .emitir(
                        dsl,
                        new EventoDominio(
                                "publicidad.factura_publicidad_generada",
                                "factura_publicidad",
                                factura,
                                carga(factura),
                                UUID.randomUUID()));
        new Relevo(
                        "publicidad",
                        dsl,
                        kafka,
                        new SimpleMeterRegistry(),
                        10,
                        Duration.ofSeconds(1),
                        Duration.ofMinutes(5),
                        Duration.ofSeconds(10))
                .relevar();
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.evento_dominio WHERE agregado_id = ? AND estado = 'PUBLICADO'",
                        factura))
                .isEqualTo(1);
    }

    private static int contar(String sql, Object... parametros) {
        return dsl.resultQuery(sql, parametros).fetchOne(0, int.class);
    }

    private static int cuentas(UUID factura) {
        return contar(
                """
                SELECT count(*)::int FROM erp.cuenta_por_cobrar
                 WHERE origen_tipo = 'FACTURA_PUBLICIDAD' AND origen_id = ? AND monto = 125.50 AND moneda = 'BOB'
                """,
                factura);
    }

    /** Espera por condicion, no por tiempo fijo (regla 80.3.4). */
    private static void esperar(String que, java.util.function.BooleanSupplier listo) throws InterruptedException {
        long hasta = System.nanoTime() + Duration.ofSeconds(40).toNanos();
        while (!listo.getAsBoolean()) {
            assertThat(System.nanoTime()).as("esperando: %s", que).isLessThan(hasta);
            TimeUnit.MILLISECONDS.sleep(200);
        }
    }

    @Test
    @DisplayName("Una factura publicada con erp apagado abre su cuenta cuando erp arranca")
    void publicadaAntes() throws Exception {
        esperar("la cuenta de la factura anterior al arranque", () -> cuentas(ANTES_DE_ARRANCAR) == 1);
    }

    @Test
    @DisplayName(
            "La misma factura en otro mensaje no abre otra cuenta, y un mensaje sin moneda no frena a los que siguen")
    void repetidaYRota() throws Exception {
        UUID factura = UUID.randomUUID();
        facturar(factura);
        esperar("la cuenta", () -> cuentas(factura) == 1);

        UUID reemitido = UUID.randomUUID();
        publicar(reemitido, JSON.writeValueAsString(carga(factura)));
        var sinMoneda = carga(UUID.randomUUID());
        sinMoneda.remove("moneda");
        publicar(UUID.randomUUID(), JSON.writeValueAsString(sinMoneda));
        UUID siguiente = UUID.randomUUID();
        facturar(siguiente);

        esperar("la factura posterior al mensaje roto", () -> cuentas(siguiente) == 1);
        esperar(
                "el reemitido consumido",
                () -> contar("SELECT count(*)::int FROM erp.evento_consumido WHERE id_evento = ?", reemitido) == 1);
        assertThat(cuentas(factura)).isEqualTo(1);
        assertThat(cuentas(UUID.fromString(sinMoneda.get("facturaPublicidadId").toString())))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · con una cuenta abierta a mano por otro importe, la factura queda en la cola muerta, a la vista")
    void diferenciaALaVista() throws Exception {
        UUID factura = new FixturaDeErp(dsl).facturaDePublicidad(UUID.randomUUID(), "125.50", "BOB");
        new FixturaDeErp(dsl)
                .sinDisparadores(
                        """
                INSERT INTO erp.cuenta_por_cobrar (origen_tipo, origen_id, monto, moneda, monto_cobrado,
                       fecha_vencimiento, estado, abierta_por)
                VALUES ('FACTURA_PUBLICIDAD', ?, 1.00, 'USD', 0, current_date + 30, 'PENDIENTE', gen_random_uuid())
                """,
                        factura);
        UUID evento = UUID.randomUUID();
        publicar(evento, JSON.writeValueAsString(carga(factura)));

        try (var muertos = new org.apache.kafka.clients.consumer.KafkaConsumer<String, String>(Map.of(
                "bootstrap.servers",
                BaseDePrueba.kafka().getBootstrapServers(),
                "group.id",
                "prueba-" + UUID.randomUUID(),
                "auto.offset.reset",
                "earliest",
                "key.deserializer",
                org.apache.kafka.common.serialization.StringDeserializer.class,
                "value.deserializer",
                org.apache.kafka.common.serialization.StringDeserializer.class))) {
            muertos.subscribe(java.util.List.of(TEMA + ".DLT"));
            esperar("la factura en la cola muerta", () -> {
                for (var r : muertos.poll(Duration.ofMillis(500))) {
                    if (evento.toString()
                            .equals(new String(
                                    r.headers().lastHeader("event_id").value(), StandardCharsets.UTF_8))) {
                        return true;
                    }
                }
                return false;
            });
        }
        assertThat(contar("SELECT count(*)::int FROM erp.evento_consumido WHERE id_evento = ?", evento))
                .isZero();
    }

    @Test
    @DisplayName("La corrección que llega antes que su factura espera su cuenta y le baja el saldo, una sola vez")
    void correccionAntesQueLaFactura() throws Exception {
        UUID factura = UUID.randomUUID();
        UUID ajuste = UUID.randomUUID();
        String correccion = JSON.writeValueAsString(Map.of(
                "ajusteId",
                ajuste.toString(),
                "facturaPublicidadId",
                factura.toString(),
                "monto",
                "125.50",
                "moneda",
                "BOB"));
        publicar("aportaya.publicidad.factura_publicidad_corregida", UUID.randomUUID(), correccion);
        facturar(factura);
        publicar("aportaya.publicidad.factura_publicidad_corregida", UUID.randomUUID(), correccion);

        String notas =
                "SELECT count(*)::int FROM erp.nota_de_credito n JOIN erp.cuenta_por_cobrar c ON c.id = n.cuenta_por_cobrar_id WHERE n.id = ? AND c.origen_id = ?";
        esperar("la nota", () -> contar(notas, ajuste, factura) == 1);
    }

    @Test
    @DisplayName("Factura, corrección y nueva liquidación por Kafka: el total queda por cobrar una sola vez")
    void unaSolaVezPorCobrar() throws Exception {
        UUID vieja = UUID.randomUUID();
        UUID nueva = UUID.randomUUID();
        UUID ajuste = UUID.randomUUID();
        facturar(vieja);
        esperar("la cuenta vieja", () -> cuentas(vieja) == 1);
        String correccion = JSON.writeValueAsString(Map.of(
                "ajusteId",
                ajuste.toString(),
                "facturaPublicidadId",
                vieja.toString(),
                "monto",
                "125.50",
                "moneda",
                "BOB"));
        publicar("aportaya.publicidad.factura_publicidad_corregida", UUID.randomUUID(), correccion);
        publicar("aportaya.publicidad.factura_publicidad_corregida", UUID.randomUUID(), correccion);
        facturar(nueva);
        esperar("la cuenta nueva", () -> cuentas(nueva) == 1);
        esperar("la nota", () -> contar("SELECT count(*)::int FROM erp.nota_de_credito WHERE id = ?", ajuste) == 1);
        assertThat(contar("SELECT count(*)::int FROM erp.correccion_de_publicidad WHERE id = ?", ajuste))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT (sum(c.monto - erp.fn_ctb_saldado('CUENTA_POR_COBRAR', c.id)) * 100)::int
                          FROM erp.cuenta_por_cobrar c WHERE c.origen_id IN (?, ?)
                        """,
                        vieja,
                        nueva))
                .isEqualTo(12550);
    }

    private static void publicar(UUID evento, String cuerpo) throws Exception {
        publicar(TEMA, evento, cuerpo);
    }

    private static void publicar(String tema, UUID evento, String cuerpo) throws Exception {
        var r = new ProducerRecord<String, String>(tema, UUID.randomUUID().toString(), cuerpo);
        r.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        kafka.send(r).get(30, TimeUnit.SECONDS);
    }
}
