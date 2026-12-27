package bo.aportaya.plataforma.archivos;

import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;

/**
 * Cada servicio entra al almacen con su propia cuenta, que solo alcanza sus carpetas (ADR-034, regla 8). Esto
 * lo comprueba al arrancar, preguntandole al almacen y no a la configuracion: una cuenta con permiso de mas anda
 * perfecto y nadie se entera. Si la cuenta ve la carpeta de otro, o no ve la suya, el servicio no arranca.
 *
 * <p>Con el almacen caido no se puede saber: se registra el error y se arranca igual. Un corte del almacen no tiene que
 * tumbar a los servicios que lo usan.
 */
public class CuentaDelAlmacen implements InitializingBean {

    /** Toda carpeta del almacen. Una nueva se suma aca y en {@code despliegue/host/cuentas-del-almacen.sh}. */
    static final List<String> CARPETAS = List.of(
            "chat",
            "comprobante",
            "factura",
            "identidad",
            "paginas-de-enlaces",
            "perfil",
            "publicidad",
            "reporte",
            "socios");

    /** El archivo sin datos que el guion deja en cada carpeta: una cuenta puede leer lo ajeno sin poder listarlo. */
    static final String CENTINELA = "comprobacion-de-acceso/centinela.txt";

    private static final Logger BITACORA = LoggerFactory.getLogger(CuentaDelAlmacen.class);
    private static final long ESPERA_MS = 3_000;
    private static final Set<String> RECHAZOS = Set.of("InvalidAccessKeyId", "NoSuchBucket", "SignatureDoesNotMatch");

    private enum Alcance {
        LA_VE,
        NO_LA_VE,
        RECHAZADA,
        NO_SE_SABE
    }

    private final String url;
    private final String usuario;
    private final String clave;
    private final String bucket;
    private final List<String> propias;

    public CuentaDelAlmacen(String url, String usuario, String clave, String bucket, String... carpetas) {
        this.url = url;
        this.usuario = usuario;
        this.clave = clave;
        this.bucket = bucket;
        this.propias = List.of(carpetas);
    }

    @Override
    public void afterPropertiesSet() {
        if (propias.isEmpty() || !CARPETAS.containsAll(propias)) {
            throw new IllegalStateException("aportaya.archivos.carpeta tiene que decir las carpetas de este servicio");
        }
        if (usuario.isBlank() || clave.isBlank()) {
            throw new IllegalStateException(
                    "Falta la cuenta propia del almacen de archivos (ARCHIVOS_USUARIO y ARCHIVOS_CLAVE)");
        }
        var cliente =
                MinioClient.builder().endpoint(url).credentials(usuario, clave).build();
        cliente.setTimeout(ESPERA_MS, ESPERA_MS, ESPERA_MS);

        for (String carpeta : propias) {
            switch (alcance(cliente, carpeta + "/")) {
                case NO_LA_VE ->
                    throw new IllegalStateException(
                            "La cuenta del almacen no tiene permiso sobre su propia carpeta: " + carpeta);
                case RECHAZADA ->
                    throw new IllegalStateException(
                            "El almacen de archivos rechaza la cuenta de este servicio: no existe, su clave es otra o el bucket no es ese");
                case NO_SE_SABE -> {
                    BITACORA.error("no se pudo comprobar el alcance de la cuenta del almacen: no responde");
                    return;
                }
                case LA_VE -> {}
            }
        }
        var ajenas = new ArrayList<String>();
        if (alcance(cliente, "") == Alcance.LA_VE) {
            ajenas.add("todas");
        }
        for (String otra : CARPETAS) {
            if (!propias.contains(otra) && (alcance(cliente, otra + "/") == Alcance.LA_VE || lee(cliente, otra))) {
                ajenas.add(otra);
            }
        }
        if (!ajenas.isEmpty()) {
            throw new IllegalStateException("La cuenta del almacen de este servicio (" + String.join(", ", propias)
                    + ") alcanza carpetas ajenas: " + String.join(", ", ajenas));
        }
    }

    private boolean lee(MinioClient cliente, String otra) {
        try {
            cliente.statObject(StatObjectArgs.builder()
                    .bucket(bucket)
                    .object(otra + "/" + CENTINELA)
                    .build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Alcance alcance(MinioClient cliente, String prefijo) {
        try {
            var hallados = cliente.listObjects(ListObjectsArgs.builder()
                            .bucket(bucket)
                            .prefix(prefijo)
                            .maxKeys(1)
                            .build())
                    .iterator();
            if (hallados.hasNext()) {
                hallados.next().get();
            }
            return Alcance.LA_VE;
        } catch (ErrorResponseException e) {
            String codigo = e.errorResponse().code();
            if ("AccessDenied".equals(codigo)) {
                return Alcance.NO_LA_VE;
            }
            if (RECHAZOS.contains(codigo)) {
                return Alcance.RECHAZADA;
            }
            BITACORA.error("el almacen respondio {} al comprobar la cuenta", codigo);
            return Alcance.NO_SE_SABE;
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("La configuracion del almacen de archivos no es valida", e);
        } catch (Exception e) {
            // Solo la clase: el mensaje puede traer la direccion firmada.
            BITACORA.error("no se pudo preguntar al almacen: {}", e.getClass().getSimpleName());
            return Alcance.NO_SE_SABE;
        }
    }
}
