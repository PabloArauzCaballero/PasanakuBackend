package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * B-42 · de punta a punta dentro del servicio: el proceso REAL de notificaciones (Spring Boot completo, sus listeners,
 * la fabrica de Kafka de la plataforma) contra un broker real y PostgreSQL real, conectado con el rol de produccion
 * {@code svc_notificaciones}. Se publican los eventos tal cual los publican aportes y nucleo-financiero (sobre del
 * outbox: {@code event_id}, {@code correlation_id}, {@code trace_id}) y se mira la base.
 *
 * <p>Cubre: un aporte aplicado deja UN envio en {@code cola_envio}; el aplicado duplicado (mismo {@code event_id}) y
 * re-emitido (otro id) no suman; y la traza del evento ({@code trace_id}) llega al evento que emite notificaciones
 * (B-28: el interceptor la pone en el MDC y el outbox la guarda en {@code metadatos}).
 *
 * <p>No cubre: aportes ni nucleo-financiero reales (los eventos se publican con el formato de sus pactos); eso es el
 * recorrido del stack local (H1.S3).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CU80AvisosDelCicloKafkaTest {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        // Cada conexion del pool asume el rol de produccion: lo que el servicio no tiene permitido, falla aca.
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_notificaciones");
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("spring.kafka.consumer.auto-offset-reset", () -> "earliest");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("WEBHOOK_SECRETO", () -> "secreto-de-prueba-solo-para-pruebas");
        // La ventana de envio no interviene: APORTE_ACREDITADO es obligatorio y sale a cualquier hora.
    }

    @BeforeAll
    static void catalogoReal() throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("sql/60_semillas"))) {
            raiz = raiz.getParent();
        }
        String semilla = Files.readString(raiz.resolve("sql/60_semillas/15-eventos-y-plantillas.sql"));
        try (Connection c = BaseDePrueba.conexion();
                var s = c.createStatement()) {
            s.execute("SET search_path TO notificaciones, public");
            s.execute(semilla);
            // La fila de 14-proveedores-externos.sql para la bandeja, con sus mismos valores.
            s.execute(
                    """
                    INSERT INTO proveedor_mensajeria (codigo, nombre, canales_soportados, url_base,
                        referencia_credenciales, costo_por_mensaje, limite_mensajes_por_segundo, prioridad, activo,
                        salud_porcentaje)
                    VALUES ('BANDEJA_INTERNA', 'Bandeja de entrada de la app — adaptador interno, sin proveedor',
                        'IN_APP', 'interno://notificaciones/bandeja', 'no-aplica', 0.0, 1000, 1, TRUE, 100.0)
                    ON CONFLICT (codigo) DO NOTHING
                    """);
        }
    }

    /** Comparten contenedor con las demas pruebas: deja el esquema vacio, como lo dejan ellas. */
    @AfterAll
    static void limpiar() {
        var fuente = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                BaseDePrueba.contenedor().getJdbcUrl(),
                BaseDePrueba.contenedor().getUsername(),
                BaseDePrueba.contenedor().getPassword());
        var dsl = org.jooq.impl.DSL.using(fuente, org.jooq.SQLDialect.POSTGRES);
        new FixturaDeNotificaciones(dsl).limpiar();
        dsl.execute("DELETE FROM notificaciones.evento_consumido WHERE consumidor LIKE 'notificaciones.aporte_%'");
    }

    private static UUID usuario() throws Exception {
        UUID id = UUID.randomUUID();
        try (Connection c = BaseDePrueba.conexion();
                PreparedStatement s = c.prepareStatement(
                        """
                        INSERT INTO identidad.usuario
                            (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                             estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                        VALUES (?, ?, 'Avisa', 'Kafka', ?, DATE '1990-01-01', 'ACTIVO', 'BASICO', 'es',
                                'America/La_Paz', now())
                        """)) {
            s.setObject(1, id);
            s.setString(2, "NK-" + id.toString().substring(0, 8));
            // Telefono sintetico NO asignable (+5910...), derivado del id: unico por usuario y sin aleatoriedad.
            s.setString(3, "+5910" + String.format("%08d", Math.floorMod(id.getLeastSignificantBits(), 100_000_000L)));
            s.executeUpdate();
        }
        return id;
    }

    private static int contar(String sql, Object... parametros) {
        try (Connection c = BaseDePrueba.conexion();
                PreparedStatement s = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                s.setObject(i + 1, parametros[i]);
            }
            try (ResultSet r = s.executeQuery()) {
                r.next();
                return r.getInt(1);
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Espera por CONDICION (no por tiempo fijo, regla 80.3.4): vuelve en cuanto se cumple, o falla al vencer. */
    private static void esperarHasta(String que, IntSupplier valor, int esperado) {
        long hasta = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (valor.getAsInt() != esperado) {
            assertThat(System.nanoTime()).as("esperando: %s", que).isLessThan(hasta);
            try {
                TimeUnit.MILLISECONDS.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }

    private static void publicar(
            KafkaProducer<String, String> productor,
            String topico,
            UUID evento,
            UUID correlacion,
            String traza,
            String cuerpo)
            throws Exception {
        var r = new ProducerRecord<String, String>(topico, UUID.randomUUID().toString(), cuerpo);
        r.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", correlacion.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("trace_id", traza.getBytes(StandardCharsets.UTF_8));
        productor.send(r).get(30, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName(
            "rls: Dado el proceso real de notificaciones · Cuando llegan por Kafka el cobro y el aplicado de un aporte (el aplicado dos veces y re-emitido) · Entonces hay UN envio en cola_envio y la traza del evento llega a lo que emite notificaciones")
    void unAporteAplicadoPorKafkaDejaUnAvisoEnLaCola() throws Exception {
        UUID usuario = usuario();
        UUID pago = UUID.randomUUID();
        UUID correlacion = UUID.randomUUID();
        String traza = UUID.randomUUID().toString();
        String prefijo = "APORTE_ACREDITADO:" + pago + ":%";
        String cobro =
                """
                {"pagoId":"%s","obligacionId":"%s","grupoId":"%s","usuarioId":"%s","participanteId":"%s",
                 "monto":"500.00","moneda":"BOB","canal":"BILLETERA_MOVIL","tipo":"APORTE_PERIODICO"}
                """
                        .formatted(pago, UUID.randomUUID(), UUID.randomUUID(), usuario, UUID.randomUUID());
        String aplicado =
                """
                {"pagoId":"%s","obligacionId":"%s","grupoId":"%s","transaccionId":"%s","asientoId":"%s",
                 "monto":"500.00","moneda":"BOB","destino":"GRUPO"}
                """
                        .formatted(pago, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        try (var productor = new KafkaProducer<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, BaseDePrueba.kafka().getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
            publicar(productor, "aportaya.aportes.aporte_cobrado", UUID.randomUUID(), correlacion, traza, cobro);
            esperarHasta(
                    "los tres avisos preparados",
                    () -> contar(
                            "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                            prefijo),
                    3);

            UUID idAplicado = UUID.randomUUID();
            UUID reemitido = UUID.randomUUID();
            String topico = "aportaya.nucleo_financiero.aporte_aplicado";
            publicar(productor, topico, idAplicado, correlacion, traza, aplicado);
            publicar(productor, topico, idAplicado, correlacion, traza, aplicado);
            publicar(productor, topico, reemitido, correlacion, traza, aplicado);
            esperarHasta(
                    "el re-emitido consumido (el ultimo de los tres)",
                    () -> contar(
                            "SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", reemitido),
                    1);
        }

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.cola_envio c
                          JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                         WHERE n.clave_deduplicacion LIKE ? AND e.canal = 'IN_APP' AND n.usuario_id = ?
                        """,
                        prefijo,
                        usuario))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.notificacion
                         WHERE clave_deduplicacion LIKE ? AND correlation_id = ?
                        """,
                        prefijo,
                        correlacion))
                .isEqualTo(3);
        // B-28 dentro del servicio: el evento que emite notificaciones lleva la traza del que consumio.
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.evento_dominio
                         WHERE tipo = 'notificaciones.notificacion_encolada' AND metadatos->>'trace_id' = ?
                        """,
                        traza))
                .isEqualTo(1);
    }
}
