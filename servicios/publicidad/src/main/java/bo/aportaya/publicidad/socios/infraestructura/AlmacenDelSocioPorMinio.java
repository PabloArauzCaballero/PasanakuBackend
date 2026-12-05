package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * {@link AlmacenDelSocio} contra el S3 de la plataforma (MinIO en desarrollo), sobre la MISMA configuracion
 * {@code aportaya.archivos.*} que usa {@code AlmacenS3Adaptador} (brecha L1-B2: plataforma no tiene ambito para estos
 * archivos). Sin {@code aportaya.archivos.url} el servicio arranca igual y TODO guardado o lectura falla cerrado con
 * {@link AlmacenNoDisponible} (503): nunca se acepta un documento que no quedo guardado. La clave del objeto la arma el
 * servidor (carpeta + UUID); el nombre que mando el navegador no se usa.
 */
@Component
public class AlmacenDelSocioPorMinio implements AlmacenDelSocio {

    private final MinioClient cliente;
    private final String bucket;

    public AlmacenDelSocioPorMinio(
            @Value("${aportaya.archivos.url:}") String url,
            @Value("${aportaya.archivos.usuario:}") String usuario,
            @Value("${aportaya.archivos.clave:}") String clave,
            @Value("${aportaya.archivos.bucket:aportaya-archivos}") String bucket) {
        this.cliente = url == null || url.isBlank()
                ? null
                : MinioClient.builder()
                        .endpoint(url)
                        .credentials(usuario, clave)
                        .build();
        this.bucket = bucket;
    }

    @Override
    public String guardar(String carpeta, byte[] datos, String tipoMime) {
        if (cliente == null) {
            throw new AlmacenNoDisponible("almacen de archivos sin configurar", null);
        }
        String nombre = carpeta + "/" + UUID.randomUUID();
        try (InputStream flujo = new ByteArrayInputStream(datos)) {
            cliente.putObject(PutObjectArgs.builder().bucket(bucket).object(nombre).stream(flujo, datos.length, -1)
                    .contentType(tipoMime)
                    .build());
        } catch (Exception e) {
            throw new AlmacenNoDisponible("no se pudo guardar el objeto", e);
        }
        return nombre;
    }

    @Override
    public byte[] leer(String claveObjeto) {
        if (cliente == null) {
            throw new AlmacenNoDisponible("almacen de archivos sin configurar", null);
        }
        try (InputStream flujo = cliente.getObject(
                GetObjectArgs.builder().bucket(bucket).object(claveObjeto).build())) {
            return flujo.readAllBytes();
        } catch (Exception e) {
            throw new AlmacenNoDisponible("no se pudo leer el objeto", e);
        }
    }
}
