package bo.aportaya.conversaciones.chat;

import bo.aportaya.plataforma.archivos.AlmacenS3Adaptador;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import java.time.Duration;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;

/**
 * El MinIO REAL de las pruebas de adjuntos (ADR-034), un contenedor por JVM como {@code BaseDePrueba.contenedor()}.
 *
 * <p>Imagen: {@code minio/minio} de Docker Hub, {@code quay.io} y {@code ghcr.io} estan bloqueadas en el entorno de
 * desarrollo (L1-A5). Se usa el empaquetado de Bitnami del mismo servidor MinIO (2025.5.24) servido por
 * {@code mirror.gcr.io}; el tag se verifico con {@code docker pull} antes de fijarlo. Las credenciales son sinteticas
 * y solo viven en el contenedor de la prueba.
 */
final class MinioDePrueba {

    static final String USUARIO = "usuario-de-ensayo";
    static final String CLAVE = "clave-de-ensayo-1234";
    static final String BUCKET = "aportaya-ensayo";

    private static final String IMAGEN = "mirror.gcr.io/bitnamilegacy/minio:2025.5.24-debian-12-r5";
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
                            .withStrategy(Wait.forHttp("/minio/health/ready").forPort(9000)))
                    .withStartupTimeout(Duration.ofMinutes(3));
            nuevo.start();
            contenedor = nuevo;
        }
        return "http://" + contenedor.getHost() + ":" + contenedor.getMappedPort(9000);
    }

    /** El adaptador de produccion apuntando a este MinIO, ya con el bucket listo para escribir. */
    static AlmacenS3Adaptador adaptador() {
        var adaptador = new AlmacenS3Adaptador(url(), USUARIO, CLAVE, BUCKET);
        long limite = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (true) {
            try {
                adaptador.listar(AmbitoArchivo.CHAT, "sin-uso");
                return adaptador;
            } catch (RuntimeException aunNoListo) {
                if (System.nanoTime() > limite) {
                    throw new IllegalStateException("El bucket de prueba no aparecio en MinIO", aunNoListo);
                }
                java.util.concurrent.locks.LockSupport.parkNanos(
                        Duration.ofMillis(250).toNanos());
            }
        }
    }
}
