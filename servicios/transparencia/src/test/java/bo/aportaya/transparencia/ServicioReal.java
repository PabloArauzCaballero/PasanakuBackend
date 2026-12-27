package bo.aportaya.transparencia;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Otro servicio de la casa, el de verdad: su jar en otro proceso, contra la misma PostgreSQL de las pruebas y con SU rol
 * de base ({@code svc_*}). Existe porque un doble del mayor aceptaba ventanas que el mayor rechaza, y ningun grupo nuevo
 * se sellaba con toda la suite en verde. El jar lo arma Gradle ({@code integrationTest} depende de su {@code bootJar}).
 */
final class ServicioReal implements AutoCloseable {

    private final Process proceso;
    private final Path bitacora;
    private final String url;

    private ServicioReal(Process proceso, Path bitacora, String url) {
        this.proceso = proceso;
        this.bitacora = bitacora;
        this.url = url;
    }

    static ServicioReal arrancar(String servicio, String jwks, Map<String, String> propias) throws IOException {
        String jar = System.getProperty("jar." + servicio);
        if (jar == null || !Files.isRegularFile(Path.of(jar))) {
            throw new IllegalStateException(
                    "falta el jar de " + servicio + ": corre la tarea integrationTest de Gradle");
        }
        int puerto;
        try (var libre = new ServerSocket(0)) {
            puerto = libre.getLocalPort();
        }
        String rol = "svc_" + servicio.replace('-', '_');
        String clave = "clave-de-prueba";
        try (var c = BaseDePrueba.conexion();
                var s = c.createStatement()) {
            s.execute("ALTER ROLE " + rol + " LOGIN PASSWORD '" + clave + "'");
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException(e);
        }
        Path bitacora = Files.createTempFile(servicio, ".log");
        var comando = new ArrayList<String>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx384m",
                "-XX:TieredStopAtLevel=1",
                "-jar",
                jar,
                "--server.port=" + puerto));
        var fabrica = new ProcessBuilder(comando).redirectErrorStream(true).redirectOutput(bitacora.toFile());
        fabrica.environment()
                .putAll(Map.of(
                        "BD_URL",
                        BaseDePrueba.contenedor().getJdbcUrl(),
                        "BD_CLAVE",
                        clave,
                        "KAFKA_URL",
                        "127.0.0.1:1",
                        "JWKS_URI",
                        jwks,
                        "SPRING_KAFKA_LISTENER_AUTO_STARTUP",
                        "false",
                        "APORTAYA_OUTBOX_HABILITADO",
                        "false"));
        fabrica.environment().putAll(propias);
        return new ServicioReal(fabrica.start(), bitacora, "http://127.0.0.1:" + puerto);
    }

    String url() {
        return url;
    }

    /** Espera a que conteste, por condicion; si el proceso muere antes, lo dice con el final de su bitacora. */
    ServicioReal listo() throws Exception {
        var http = HttpClient.newHttpClient();
        var vivo = HttpRequest.newBuilder(URI.create(url + "/actuator/health/liveness"))
                .timeout(Duration.ofSeconds(2))
                .build();
        long hasta = System.nanoTime() + Duration.ofSeconds(90).toNanos();
        while (proceso.isAlive() && System.nanoTime() < hasta) {
            try {
                if (http.send(vivo, HttpResponse.BodyHandlers.discarding()).statusCode() == 200) {
                    return this;
                }
            } catch (IOException todavia) {
                TimeUnit.MILLISECONDS.sleep(300);
            }
        }
        var lineas = Files.readAllLines(bitacora);
        close();
        throw new IllegalStateException(
                "no arranco:\n" + String.join("\n", lineas.subList(Math.max(0, lineas.size() - 30), lineas.size())));
    }

    @Override
    public void close() {
        proceso.destroy();
        try {
            if (!proceso.waitFor(10, TimeUnit.SECONDS)) {
                proceso.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            proceso.destroyForcibly();
        }
    }
}
