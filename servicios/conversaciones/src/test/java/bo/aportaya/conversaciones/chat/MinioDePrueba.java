package bo.aportaya.conversaciones.chat;

import bo.aportaya.plataforma.archivos.AlmacenS3Adaptador;
import java.util.Base64;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;
import org.testcontainers.images.builder.Transferable;

/**
 * El MinIO REAL de las pruebas de adjuntos (ADR-034), un contenedor por JVM como {@code BaseDePrueba.contenedor()}.
 *
 * <p>Imagen: {@code minio/minio} de Docker Hub, {@code quay.io} y {@code ghcr.io} estan bloqueadas en el entorno de
 * desarrollo (L1-A5). Se usa el empaquetado de Bitnami del mismo servidor MinIO (2025.5.24) servido por
 * {@code mirror.gcr.io}; fijado por digest (tag 2025.5.24-debian-12-r5, verificado con {@code docker pull}); el arranque mide ~6 s, dentro del plazo por defecto de Testcontainers. Las credenciales son sinteticas
 * y solo viven en el contenedor de la prueba.
 */
final class MinioDePrueba {

    static final String USUARIO = "usuario-de-ensayo";
    static final String CLAVE = "clave-de-ensayo-1234";
    static final String BUCKET = "aportaya-ensayo";

    private static final String IMAGEN =
            "mirror.gcr.io/bitnamilegacy/minio@sha256:451fe6858cb770cc9d0e77ba811ce287420f781c7c1b806a386f6896471a349c";
    private static GenericContainer<?> contenedor;

    private MinioDePrueba() {}

    static synchronized String url() {
        if (contenedor == null) {
            var nuevo = new GenericContainer<>(IMAGEN)
                    .withEnv("MINIO_ROOT_USER", USUARIO)
                    .withEnv("MINIO_ROOT_PASSWORD", CLAVE)
                    .withEnv("MINIO_DEFAULT_BUCKETS", BUCKET)
                    .withExposedPorts(9000)
                    // La imagen arranca MinIO, crea los buckets, lo DETIENE y lo vuelve a arrancar: /health/ready ya
                    // responde en la primera instancia (una subida grande caia en el reinicio: «Broken pipe»).
                    // «Docs:» solo lo imprime la instancia definitiva.
                    .waitingFor(new WaitAllStrategy()
                            .withStrategy(Wait.forLogMessage(".*Docs: https://docs.min.io.*", 1))
                            .withStrategy(Wait.forHttp("/minio/health/ready").forPort(9000)));
            nuevo.start();
            contenedor = nuevo;
        }
        return "http://" + contenedor.getHost() + ":" + contenedor.getMappedPort(9000);
    }

    /** Los bytes del objeto tal como estan guardados, sin pasar por el adaptador. */
    static byte[] crudo(String objeto) {
        return Base64.getDecoder().decode(enElContenedor("mc cat ensayo/" + BUCKET + "/" + objeto + " | base64 -w0"));
    }

    /** Lo que el almacen sabe del objeto ademas de sus bytes: tipo y metadatos. */
    static String metadatos(String objeto) {
        return enElContenedor("mc stat --json ensayo/" + BUCKET + "/" + objeto);
    }

    /** Deja un objeto como lo dejaba una version anterior del servicio. */
    static void ponerCrudo(String objeto, byte[] datos) {
        url();
        contenedor.copyFileToContainer(Transferable.of(datos), "/tmp/crudo");
        enElContenedor("mc cp --quiet /tmp/crudo ensayo/" + BUCKET + "/" + objeto + " >/dev/null");
    }

    private static String enElContenedor(String orden) {
        url();
        try {
            var r = contenedor.execInContainer(
                    "bash",
                    "-c",
                    "export MC_CONFIG_DIR=/tmp/mc; mc alias set ensayo http://127.0.0.1:9000 " + USUARIO + " " + CLAVE
                            + " >/dev/null && " + orden);
            if (r.getExitCode() != 0) {
                throw new IllegalStateException(r.getStderr());
            }
            return r.getStdout().strip();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /**
     * El adaptador de produccion apuntando a este MinIO. El bucket ya existe: la imagen lo crea ANTES de imprimir
     * {@code Docs:}, que es la condicion que espera {@link #url()}. Si no estuviera, la primera operacion falla con el
     * error real.
     */
    static AlmacenS3Adaptador adaptador() {
        return new AlmacenS3Adaptador(url(), USUARIO, CLAVE, BUCKET);
    }
}
