package bo.aportaya.plataforma.mensajeria.hilos;

import java.io.IOException;
import java.io.UncheckedIOException;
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
import java.util.stream.Stream;

/** {@link ServicioDeEnsayo} en otra JVM, con UN solo portador de hilos virtuales (el contenedor de 0,5 CPU). */
final class ProcesoDeEnsayo implements AutoCloseable {

    private final Process proceso;
    private final Path bitacora;
    private final int puerto;
    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    private ProcesoDeEnsayo(Process proceso, Path bitacora, int puerto) {
        this.proceso = proceso;
        this.bitacora = bitacora;
        this.puerto = puerto;
    }

    static ProcesoDeEnsayo arrancar(List<String> opcionesDeJvm, List<String> propiedades) {
        try {
            int puerto = puertoLibre();
            Path bitacora = Files.createTempFile("servicio-de-ensayo", ".log");
            List<String> comando = new ArrayList<>();
            comando.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
            comando.add("-Djdk.virtualThreadScheduler.parallelism=1");
            // Sin portadores de reserva. La JVM compensa el pinning de `select` sumando hilos (hasta 256), y con esa
            // compensacion la prueba pasa aun sin arreglo; en TEST no alcanzo (los ForkJoinPool-1-worker quedaron
            // tomados). Con el tope en 1 la prueba exige lo que importa: que ningun consumidor USE un portador.
            comando.add("-Djdk.virtualThreadScheduler.maxPoolSize=1");
            comando.add("-XX:ActiveProcessorCount=1");
            comando.add("-Xmx384m");
            comando.addAll(opcionesDeJvm);
            comando.add("-cp");
            comando.add(System.getProperty("java.class.path"));
            comando.add(ServicioDeEnsayo.class.getName());
            comando.add("--server.port=" + puerto);
            propiedades.forEach(p -> comando.add("--" + p));
            Process proceso = new ProcessBuilder(comando)
                    .redirectErrorStream(true)
                    .redirectOutput(bitacora.toFile())
                    .start();
            return new ProcesoDeEnsayo(proceso, bitacora, puerto);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int puertoLibre() throws IOException {
        try (ServerSocket libre = new ServerSocket(0)) {
            return libre.getLocalPort();
        }
    }

    boolean vivo() {
        return proceso.isAlive();
    }

    /** El cuerpo, o {@code "SIN_RESPUESTA"} si no contesta a tiempo: eso es el cuelgue. */
    String pedir(String ruta, Duration plazo) {
        try {
            HttpResponse<String> r = http.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                            .timeout(plazo)
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            return r.statusCode() + " " + r.body();
        } catch (IOException e) {
            return "SIN_RESPUESTA " + e.getClass().getSimpleName();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    String bitacora() {
        try {
            return Files.readString(bitacora);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Las lineas finales: es lo que va en el mensaje de un fallo. */
    String cola() {
        try (Stream<String> lineas = bitacora().lines()) {
            List<String> todas = lineas.toList();
            return String.join("\n", todas.subList(Math.max(0, todas.size() - 60), todas.size()));
        }
    }

    /** Volcado con hilos virtuales incluidos, como el que se saco en TEST. */
    String volcado() {
        try {
            Path destino = Files.createTempDirectory("volcado").resolve("hilos.txt");
            new ProcessBuilder(
                            Path.of(System.getProperty("java.home"), "bin", "jcmd")
                                    .toString(),
                            Long.toString(proceso.pid()),
                            "Thread.dump_to_file",
                            destino.toString())
                    .inheritIO()
                    .start()
                    .waitFor();
            return Files.readString(destino);
        } catch (IOException e) {
            return "sin volcado: " + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "sin volcado";
        }
    }

    @Override
    public void close() {
        proceso.destroy();
        try {
            if (!proceso.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) {
                proceso.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            proceso.destroyForcibly();
        }
    }
}
