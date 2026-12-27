package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * El armado comun de las pruebas de punta a punta de notificaciones con Kafka real: el proceso REAL (Spring Boot
 * completo, la fabrica de Kafka de la plataforma) contra un broker y una PostgreSQL reales, conectado con el rol de
 * produccion {@code svc_notificaciones}, con el catalogo real sembrado.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
// R12-14: cada clase cierra su contexto al terminar. Si quedara vivo (cache de contextos), sus oyentes seguirian
// consumiendo los eventos de la clase siguiente y una prueba de «encender sin offsets» pasaria por el oyente de otra.
@DirtiesContext
abstract class BaseDeAvisosPorKafka {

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
        // R12-14: `auto-offset-reset` NO se fuerza: vale el de application.yml (antes se forzaba `earliest` y tapaba el
        // `latest` de produccion, que pierde lo publicado mientras el consumidor estuvo apagado).
        // R12-09: el consumidor de avisos esta apagado por omision; estas pruebas lo encienden a proposito.
        registro.add("aportaya.notificaciones.avisos-del-ciclo.habilitado", () -> "true");
        // Reintentos cortos para que el caso «falla por permiso» llegue a la cola muerta rapido; la forma es la de
        // produccion (exponencial con tope), solo cambian los tiempos.
        registro.add("aportaya.kafka.reintentos.maximo", () -> "2");
        registro.add("aportaya.kafka.reintentos.espera-inicial", () -> "PT0.2S");
        registro.add("aportaya.kafka.reintentos.espera-maxima", () -> "PT0.4S");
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

    /**
     * Comparten contenedor con las demas pruebas: deja el esquema vacio, como lo dejan ellas. Antes apaga los oyentes:
     * {@code @DirtiesContext} cierra el contexto DESPUES de este metodo, y un aviso que se guarda mientras se borra deja
     * la limpieza a medias y le ensucia la cuenta a la clase siguiente.
     */
    @AfterAll
    static void limpiar(@Autowired KafkaListenerEndpointRegistry oyentes) {
        oyentes.stop();
        assertThat(oyentes.getAllListenerContainers())
                .as("un oyente sigue escribiendo")
                .noneMatch(MessageListenerContainer::isChildRunning);
        var fuente = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                BaseDePrueba.contenedor().getJdbcUrl(),
                BaseDePrueba.contenedor().getUsername(),
                BaseDePrueba.contenedor().getPassword());
        var dsl = org.jooq.impl.DSL.using(fuente, org.jooq.SQLDialect.POSTGRES);
        new FixturaDeNotificaciones(dsl).limpiar();
        dsl.execute("DELETE FROM notificaciones.evento_consumido WHERE consumidor LIKE 'notificaciones.%'");
    }

    protected static UUID usuario() throws Exception {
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
            s.setString(2, "NK-" + SufijoUnico.nuevo());
            // Telefono sintetico NO asignable (+5910...), del mismo contador: no se repite en la corrida.
            s.setString(3, "+5910" + String.format("%08d", Integer.parseInt(SufijoUnico.nuevo(), 16)));
            s.executeUpdate();
        }
        return id;
    }

    protected static int contar(String sql, Object... parametros) {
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
    protected static void esperarHasta(String que, IntSupplier valor, int esperado) {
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

    protected static void publicar(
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
}
