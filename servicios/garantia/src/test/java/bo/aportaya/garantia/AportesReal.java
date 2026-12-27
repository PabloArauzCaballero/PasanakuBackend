package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.infraestructura.ObligacionesEnMoraPorHttp;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.springframework.web.client.RestClient;

/**
 * El proceso REAL de `aportes` para {@link CU25MoraContraAportesRealTest}, como {@link GruposReal}: su {@code bootJar} corre
 * aparte sobre la misma PostgreSQL. Su trabajo diario de mora corre cada dos segundos, para no esperar a la madrugada.
 */
final class AportesReal {

    private AportesReal() {}

    private static int puerto;
    private static Process proceso;

    static void levantar() throws Exception {
        GruposReal.publicarLaClave();
        puerto = GruposReal.puertoLibre();
        arrancar();
    }

    static void apagarTodo() throws Exception {
        parar();
        GruposReal.jwks.stop(0);
    }

    static boolean vivo() {
        return proceso != null && proceso.isAlive();
    }

    static void parar() throws Exception {
        if (proceso != null) {
            proceso.destroy();
            if (!proceso.waitFor(15, TimeUnit.SECONDS)) {
                proceso.destroyForcibly().waitFor();
            }
        }
    }

    static void arrancar() throws Exception {
        var contenedor = BaseDePrueba.contenedor();
        Path bitacora = Files.createTempFile("aportes-real-", ".log");
        proceso = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-jar",
                        jar().toString(),
                        "--server.port=" + puerto,
                        "--spring.profiles.active=test",
                        "--spring.datasource.url=" + contenedor.getJdbcUrl(),
                        "--spring.datasource.username=" + contenedor.getUsername(),
                        "--spring.datasource.password=" + contenedor.getPassword(),
                        "--spring.kafka.bootstrap-servers=localhost:9092",
                        "--aportaya.jwt.jwks-uri=http://127.0.0.1:"
                                + GruposReal.jwks.getAddress().getPort() + "/jwks.json",
                        "--aportaya.aportes.trabajos.mora.cron=*/2 * * * * *",
                        "--aportaya.aportes.webhook.secreto=secreto-sintetico-solo-para-esta-prueba",
                        "--SEGURIDAD_PIMIENTA=pimienta-de-prueba")
                .redirectErrorStream(true)
                .redirectOutput(bitacora.toFile())
                .start();
        long limite = System.nanoTime() + Duration.ofSeconds(150).toNanos();
        while (System.nanoTime() < limite) {
            assertThat(proceso.isAlive())
                    .as("aportes murio al arrancar; bitacora en %s", bitacora)
                    .isTrue();
            try {
                // Cualquier respuesta HTTP (aqui un 401: sin token) prueba que el proceso ya sirve.
                GruposReal.HTTP.send(
                        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/aportes/obligaciones/"
                                        + UUID.randomUUID() + "/para-declaracion"))
                                .build(),
                        HttpResponse.BodyHandlers.discarding());
                return;
            } catch (IOException aunNoEscucha) {
                TimeUnit.MILLISECONDS.sleep(500);
            }
        }
        throw new AssertionError("aportes no respondio a tiempo; bitacora en " + bitacora);
    }

    static ObligacionesEnMoraPorHttp adaptador() throws Exception {
        var fabrica = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(1000);
        fabrica.setReadTimeout(5000);
        return new ObligacionesEnMoraPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + puerto,
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija(GruposReal.token("SERVICIO_GARANTIA", "SERVICIO_GARANTIA")));
    }

    private static Path jar() throws IOException {
        String carpeta = System.getProperty("aportaya.pruebas.aportes-jar-dir");
        assertThat(carpeta).as("la fija el build de garantia").isNotNull();
        try (Stream<Path> jars = Files.list(Path.of(carpeta))) {
            List<Path> candidatos = jars.filter(p -> p.getFileName().toString().matches("aportes-.*\\.jar"))
                    .filter(p -> !p.getFileName().toString().contains("plain"))
                    .toList();
            assertThat(candidatos).as("el bootJar de aportes en %s", carpeta).hasSize(1);
            return candidatos.get(0);
        }
    }
}
