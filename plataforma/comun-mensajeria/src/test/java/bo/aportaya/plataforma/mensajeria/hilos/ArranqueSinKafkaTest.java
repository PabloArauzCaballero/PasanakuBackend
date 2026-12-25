package bo.aportaya.plataforma.mensajeria.hilos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * N1 · con el nombre {@code kafka} sin resolver el servicio tiene que levantar, atender y guardar; cuando el broker
 * aparece, consumir y vaciar el outbox sin reiniciarse, sin perder y sin duplicar.
 */
class ArranqueSinKafkaTest {

    private static final int EVENTOS = 30;
    private static final Duration PLAZO = Duration.ofSeconds(2);

    @Test
    @Timeout(value = 420, unit = TimeUnit.SECONDS) // dos recuperaciones y dos ventanas sin broker
    @DisplayName("sin resolver `kafka`: levanta y guarda; al aparecer consume todo una vez; un corte no pierde nada")
    void arrancaSinBrokerYSeRecupera() throws Exception {
        var kafka = BaseDePrueba.kafka();
        String puerto = kafka.getBootstrapServers()
                .substring(kafka.getBootstrapServers().lastIndexOf(':') + 1);
        // La JVM relee este archivo en cada consulta: agregarle `kafka` es «levantar el DNS».
        Path nombres = Files.createTempFile("hosts", "");
        Files.writeString(nombres, "127.0.0.1 localhost\n");
        ejecutar("delete from nucleo_financiero.evento_dominio");
        Set<String> primeros = insertar(EVENTOS);

        var propiedades = new ArrayList<>(PropiedadesDeEnsayo.de("kafka:" + puerto));
        propiedades.add("aportaya.outbox.intentos-maximos=3");
        propiedades.add("aportaya.outbox.backoff-base=PT0.2S");
        propiedades.add("aportaya.kafka.conexion.espera-maxima=PT2S");

        try (var servicio = ProcesoDeEnsayo.arrancar(List.of("-Djdk.net.hosts.file=" + nombres), propiedades)) {
            Espera.hasta(Duration.ofSeconds(60), Duration.ofMillis(500), "arranco sin broker", () -> {
                assertThat(servicio.vivo()).as(servicio.cola()).isTrue();
                return servicio.bitacora().contains("Started ServicioDeEnsayo");
            });
            pausa(Duration.ofSeconds(20));

            assertThat(servicio.vivo()).as(servicio.cola()).isTrue();
            assertThat(servicio.pedir("/ping", PLAZO)).startsWith("200 ");
            assertThat(servicio.pedir("/actuator/health/readiness", PLAZO))
                    .startsWith("200 ")
                    .contains("UP");
            assertThat(contar("estado = 'PENDIENTE' and intentos = 0")).isEqualTo(EVENTOS);
            long avisos = contarEnBitacora(servicio, "Kafka no contesta");
            long lineas = servicio.bitacora().lines().count();
            System.out.printf(
                    "SIN BROKER 20 s: pendientes=%d, avisos propios=%d, lineas de log=%d%n",
                    contar("estado = 'PENDIENTE'"), avisos, lineas);
            assertThat(avisos).isEqualTo(1);

            Files.writeString(nombres, "127.0.0.1 kafka\n", StandardOpenOption.APPEND);
            esperarEntrega(servicio, primeros, EVENTOS);
            assertThat(repetidos(servicio)).as("entregados mas de una vez").isZero();
            System.out.printf(
                    "CON BROKER: publicados=%d, recibidos=%d, repetidos=0%n",
                    contar("estado = 'PUBLICADO'"), primeros.size());

            // Corte en caliente: el broker deja de contestar con los oyentes ya conectados.
            kafka.getDockerClient().pauseContainerCmd(kafka.getContainerId()).exec();
            Set<String> durante;
            try {
                durante = insertar(10);
                pausa(Duration.ofSeconds(25));
                assertThat(servicio.pedir("/ping", PLAZO)).startsWith("200 ");
                assertThat(servicio.pedir("/actuator/health/readiness", PLAZO)).startsWith("200 ");
                assertThat(contar("estado = 'FALLIDO'")).isZero();
                assertThat(contar("intentos > 1")).isZero();
                System.out.printf("CORTE 25 s: sin publicar=%d, FALLIDO=0%n", contar("estado <> 'PUBLICADO'"));
            } finally {
                kafka.getDockerClient()
                        .unpauseContainerCmd(kafka.getContainerId())
                        .exec();
            }
            esperarEntrega(servicio, durante, EVENTOS + 10);
            // Al-menos-una-vez: lo que quedo en el bufer del productor durante el corte puede llegar dos veces.
            System.out.printf(
                    "VUELTA: publicados=%d, repetidos=%d%n", contar("estado = 'PUBLICADO'"), repetidos(servicio));
            assertThat(servicio.vivo()).isTrue();
        }
    }

    private static void esperarEntrega(ProcesoDeEnsayo servicio, Set<String> esperados, int publicados) {
        try {
            Espera.hasta(Duration.ofSeconds(90), Duration.ofSeconds(1), "outbox vacio y todo consumido", () -> {
                String recibidos = servicio.pedir("/recibidos", PLAZO);
                return contar("estado = 'PUBLICADO'") == publicados
                        && esperados.stream().allMatch(recibidos::contains);
            });
        } catch (IllegalStateException nunca) {
            throw new AssertionError(
                    nunca.getMessage() + "; publicados=" + contar("estado = 'PUBLICADO'") + "\n" + servicio.cola());
        }
    }

    private static long repetidos(ProcesoDeEnsayo servicio) {
        return Pattern.compile("\":([2-9]|\\d{2,})")
                .matcher(servicio.pedir("/recibidos", PLAZO).substring(4))
                .results()
                .count();
    }

    private static long contarEnBitacora(ProcesoDeEnsayo servicio, String texto) {
        return servicio.bitacora().lines().filter(l -> l.contains(texto)).count();
    }

    private static Set<String> insertar(int cuantos) {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < cuantos; i++) {
            UUID id = UUID.randomUUID();
            ids.add(id.toString());
            ejecutar("insert into nucleo_financiero.evento_dominio"
                    + " (id, tipo, agregado, agregado_id, payload, correlation_id, estado, intentos) values ('" + id
                    + "', 'nucleo_financiero.evento_de_prueba', 'prueba', '" + UUID.randomUUID() + "', '{}', '"
                    + UUID.randomUUID() + "', 'PENDIENTE', 0)");
        }
        return ids;
    }

    private static void ejecutar(String sql) {
        try (Connection c = BaseDePrueba.conexion();
                Statement s = c.createStatement()) {
            s.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long contar(String condicion) {
        try (Connection c = BaseDePrueba.conexion();
                Statement s = c.createStatement();
                ResultSet r =
                        s.executeQuery("select count(*) from nucleo_financiero.evento_dominio where " + condicion)) {
            r.next();
            return r.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void pausa(Duration cuanto) {
        // Por tiempo a proposito: lo que se observa es lo que NO pasa mientras no hay broker.
        try {
            Thread.sleep(cuanto);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UncheckedIOException(new IOException("interrumpido"));
        }
    }
}
