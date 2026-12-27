package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.errors.ErrorResponseException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * {@link AlmacenDelSocio} contra el S3 de la plataforma (MinIO en desarrollo), sobre la MISMA configuracion
 * {@code aportaya.archivos.*} que usa {@code AlmacenS3Adaptador} (brecha L1-B2: plataforma no tiene ambito para estos
 * archivos). Sin {@code aportaya.archivos.url} el servicio arranca igual y TODO guardado o lectura falla cerrado con
 * {@link AlmacenNoDisponible} (503): nunca se acepta un documento que no quedo guardado. La clave del objeto la arma el
 * servidor (carpeta + UUID); el nombre que mando el navegador no se usa.
 *
 * <p>Regla 98.2 (R0-641 #10): timeouts EXPLICITOS ({@code aportaya.socios.almacen.*}) y un circuit breaker con los
 * parametros comunes ({@link ConfiguracionDeCircuito}): con el almacen caido, despues de la ventana se deja de llamar y
 * se responde 503 al instante. Una respuesta de error del propio S3 (objeto inexistente) no cuenta como caida.
 */
@Component
public class AlmacenDelSocioPorMinio implements AlmacenDelSocio {

    private static final Logger BITACORA = LoggerFactory.getLogger(AlmacenDelSocioPorMinio.class);

    private final MinioClient cliente;
    private final String bucket;
    private final CircuitBreaker circuito;
    private final Counter faltantes;

    public AlmacenDelSocioPorMinio(
            @Value("${aportaya.archivos.url:}") String url,
            @Value("${aportaya.archivos.usuario:}") String usuario,
            @Value("${aportaya.archivos.clave:}") String clave,
            @Value("${aportaya.archivos.bucket:aportaya-archivos}") String bucket,
            @Value("${aportaya.socios.almacen.timeout-conexion:PT3S}") Duration conexion,
            @Value("${aportaya.socios.almacen.timeout-lectura:PT30S}") Duration lectura,
            ConfiguracionDeCircuito configuracion,
            MeterRegistry metricas) {
        this.faltantes = Counter.builder("aportaya.publicidad.archivos.faltantes")
                .description("Lecturas de un archivo que la base conoce y el almacen no tiene")
                .register(metricas);
        if (url == null || url.isBlank()) {
            this.cliente = null;
        } else {
            this.cliente = MinioClient.builder()
                    .endpoint(url)
                    .credentials(usuario, clave)
                    .build();
            this.cliente.setTimeout(conexion.toMillis(), lectura.toMillis(), lectura.toMillis());
        }
        this.bucket = bucket;
        this.circuito = CircuitBreaker.of(
                "almacen-del-socio",
                CircuitBreakerConfig.custom()
                        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                        .slidingWindowSize(configuracion.ventana())
                        .minimumNumberOfCalls(configuracion.ventana())
                        .failureRateThreshold(configuracion.umbralDeFallos())
                        .waitDurationInOpenState(configuracion.esperaAbierto())
                        .permittedNumberOfCallsInHalfOpenState(configuracion.llamadasDePrueba())
                        .ignoreExceptions(ErrorResponseException.class)
                        .build());
        this.circuito
                .getEventPublisher()
                .onStateTransition(
                        evento -> BITACORA.warn("circuito hacia el almacen: {}", evento.getStateTransition()));
    }

    @Override
    public String guardar(String carpeta, byte[] datos, String tipoMime) {
        String nombre = carpeta + "/" + UUID.randomUUID();
        protegida("no se pudo guardar el objeto", () -> {
            try (InputStream flujo = new ByteArrayInputStream(datos)) {
                cliente.putObject(PutObjectArgs.builder().bucket(bucket).object(nombre).stream(flujo, datos.length, -1)
                        .contentType(tipoMime)
                        .build());
            }
            return null;
        });
        return nombre;
    }

    @Override
    public byte[] leer(String claveObjeto) {
        return protegida("no se pudo leer el objeto", () -> {
            try (InputStream flujo = cliente.getObject(
                    GetObjectArgs.builder().bucket(bucket).object(claveObjeto).build())) {
                return flujo.readAllBytes();
            }
        });
    }

    private <T> T protegida(String motivo, Callable<T> llamada) {
        if (cliente == null) {
            throw new AlmacenNoDisponible("almacen de archivos sin configurar", null);
        }
        try {
            return circuito.executeCallable(llamada);
        } catch (CallNotPermittedException abierto) {
            throw new AlmacenNoDisponible("circuito abierto hacia el almacen", abierto);
        } catch (ErrorResponseException respondio) {
            if ("NoSuchKey".equals(respondio.errorResponse().code())) {
                faltantes.increment();
                throw new ArchivoInexistente(respondio);
            }
            throw new AlmacenNoDisponible(motivo, respondio);
        } catch (Exception e) {
            throw new AlmacenNoDisponible(motivo, e);
        }
    }
}
