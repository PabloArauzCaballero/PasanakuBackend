package bo.aportaya.plataforma.archivos;

import bo.aportaya.plataforma.dominio.CupoDeMemoria;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.LecturaPorTramos;
import bo.aportaya.plataforma.dominio.MedidasDeFoto;
import bo.aportaya.plataforma.dominio.PlazosDeSubida;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioAsyncClient;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import io.minio.http.HttpUtils;
import io.minio.http.Method;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * El almacen contra un servidor S3 — en desarrollo, MinIO.
 *
 * <p>Guarda en un bucket con versionado: reemplazar un objeto crea una version nueva y
 * la anterior sigue ahi, que es lo que exige el ADR-034 para evidencia legal.
 *
 * <p>El contenido se lee entero a memoria antes de subir, y a proposito: hay que
 * mirarle los primeros bytes para decidir el tipo y calcular el SHA-256 del mismo
 * contenido que se sube. Los tamaños maximos son de megabytes, no de gigabytes, y
 * cuantos hay en memoria a la vez lo acota quien sube, con {@code CupoDeMemoria}.
 */
public class AlmacenS3Adaptador implements AlmacenDeArchivos {

    private static final String ESQUEMA = "s3";

    private final MinioClient cliente;
    /** Asincrono para guardar: el plazo es de todo el guardado (ubicacion y subida), no de cada pedido. */
    private final MinioAsyncClient paraGuardar;

    private final String bucket;

    private final CupoDeMemoria cupo;

    public AlmacenS3Adaptador(String url, String usuario, String clave, String bucket) {
        this(url, usuario, clave, bucket, CupoDeMemoria.DE_SUBIDAS);
    }

    AlmacenS3Adaptador(String url, String usuario, String clave, String bucket, CupoDeMemoria cupo) {
        this.cupo = cupo;
        long porPaso = PlazosDeSubida.GUARDADO.toMillis();
        var http = HttpUtils.newDefaultHttpClient(PlazosDeSubida.CONEXION.toMillis(), porPaso, porPaso);
        var conTope = http.newBuilder().callTimeout(PlazosDeSubida.GUARDADO).build();
        this.cliente = MinioClient.builder()
                .endpoint(url)
                .credentials(usuario, clave)
                .httpClient(http)
                .build();
        this.paraGuardar = MinioAsyncClient.builder()
                .endpoint(url)
                .credentials(usuario, clave)
                .httpClient(conTope)
                .build();
        this.bucket = bucket;
    }

    @Override
    public ArchivoGuardado guardar(ContenidoEntrante contenido, AmbitoArchivo ambito, DestinoDeObjeto destino) {
        if (contenido.bytes() > 0) {
            ambito.exigirQueQuepa(contenido.bytes()); // lo que ya dice que no cabe ni se empieza a leer
        }
        byte[] recibido = leerTodo(contenido.datos(), ambito);
        ambito.exigirQueQuepa(recibido.length);
        String tipo = TipoPorContenido.detectar(recibido);
        ambito.exigirTipoAdmitido(tipo);
        // El peso y la huella que se devuelven son los de lo guardado, no los de lo que se mando (condicion 111).
        byte[] datos = ambito.quitaElRastro() ? sinRastro(recibido, tipo) : recibido;
        if (ambito.quitaElRastro() && FotoSinRastro.esFoto(tipo) && !MedidasDeFoto.admite(datos, tipo)) {
            throw new ErrorDeDominio("La foto es demasiado grande: hasta 8000 de lado y 25 millones de píxeles.");
        }

        ClaveObjeto clave = nuevaClave(ambito, destino, tipo);
        // Desde antes de armar el pedido: la primera vez, cargar el cliente tambien gasta del plazo.
        long limite = System.nanoTime() + PlazosDeSubida.GUARDADO.toNanos();
        try (InputStream flujo = new ByteArrayInputStream(datos)) {
            paraGuardar
                    .putObject(PutObjectArgs.builder().bucket(bucket).object(clave.nombreEnBucket()).stream(
                                    flujo, datos.length, -1)
                            .contentType(tipo)
                            .userMetadata(metadatos(ambito, contenido.nombreOriginal()))
                            .build())
                    .get(limite - System.nanoTime(), TimeUnit.NANOSECONDS);
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ErrorDeDominio("No pudimos guardar el archivo. Probá de nuevo.", e);
        }
        return new ArchivoGuardado(clave, sha256(datos), tipo, datos.length);
    }

    @Override
    public ContenidoAlmacenado leer(ClaveObjeto clave) {
        try {
            var info = cliente.statObject(StatObjectArgs.builder()
                    .bucket(bucket)
                    .object(clave.nombreEnBucket())
                    .build());
            // De corrido lo ya limpio; lo de antes se limpia al entregarlo, sin tocar el original.
            return quitaElRastro(clave) && !guardadoLimpio(info)
                    ? limpiadoAlEntregar(clave, info.size())
                    : new ContenidoAlmacenado(abrir(clave), info.size(), info.contentType());
        } catch (ServicioNoDisponible sinLugar) {
            throw sinLugar;
        } catch (Exception e) {
            throw new ErrorDeDominio("No encontramos ese archivo", e);
        }
    }

    /** El enlace entrega el objeto tal como esta: si es de los que ve otra persona, solo se da cuando ya esta limpio. */
    @Override
    public String urlTemporal(ClaveObjeto clave, Duration vigencia) {
        try {
            if (quitaElRastro(clave)) {
                var info = cliente.statObject(StatObjectArgs.builder()
                        .bucket(bucket)
                        .object(clave.nombreEnBucket())
                        .build());
                if (!guardadoLimpio(info)) {
                    exigirSinRastro(clave, info.size());
                }
            }
            return cliente.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(clave.nombreEnBucket())
                    .expiry((int) vigencia.toSeconds())
                    .build());
        } catch (ServicioNoDisponible sinLugar) {
            throw sinLugar;
        } catch (Exception e) {
            throw new ErrorDeDominio("No pudimos preparar el enlace del archivo", e);
        }
    }

    /** Lo que hay en la carpeta de alguien: comprueba el expediente sin abrir fotos (listar no es mirar). */
    @Override
    public java.util.List<ClaveObjeto> listar(AmbitoArchivo ambito, String carpeta) {
        String prefijo = ambito.prefijo() + "/" + DestinoDeObjeto.carpetaValida(carpeta) + "/";
        var claves = new java.util.ArrayList<ClaveObjeto>();
        try {
            for (var resultado : cliente.listObjects(io.minio.ListObjectsArgs.builder()
                    .bucket(bucket)
                    .prefix(prefijo)
                    .recursive(true)
                    .build())) {
                claves.add(new ClaveObjeto(ESQUEMA, resultado.get().objectName()));
            }
        } catch (Exception e) {
            throw new ErrorDeDominio("No pudimos listar los archivos de esa carpeta", e);
        }
        return java.util.List.copyOf(claves);
    }

    @Override
    public void marcarDeBaja(ClaveObjeto clave, String motivo) {
        // Baja LOGICA: se etiqueta; solo el barrido de retencion borra bytes, al vencer el plazo.
        try {
            cliente.setObjectTags(io.minio.SetObjectTagsArgs.builder()
                    .bucket(bucket)
                    .object(clave.nombreEnBucket())
                    .tags(Map.of("baja", "si", "motivo", seguro(motivo)))
                    .build());
        } catch (Exception e) {
            throw new ErrorDeDominio("No pudimos marcar el archivo de baja", e);
        }
    }

    /** `identidad/<usuarioId>/anverso-<uuid>.jpg`: el UUID evita pisar la foto anterior (ADR-034, no se sobrescribe). */
    private static ClaveObjeto nuevaClave(AmbitoArchivo ambito, DestinoDeObjeto destino, String tipo) {
        String ruta = "%s/%s/%s-%s%s"
                .formatted(ambito.prefijo(), destino.carpeta(), destino.etiqueta(), UUID.randomUUID(), extension(tipo));
        return new ClaveObjeto(ESQUEMA, ruta);
    }

    private static String extension(String tipo) {
        return switch (tipo) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "application/pdf" -> ".pdf";
            default -> "";
        };
    }

    private static byte[] leerTodo(InputStream entrada, AmbitoArchivo ambito) {
        try {
            // Un byte mas que el maximo: si lo hay, el archivo no cabe y se corta ahi
            // en vez de cargarse entero para despues rechazarlo.
            return LecturaPorTramos.hasta(entrada, (int) ambito.tamanoMaximo() + 1);
        } catch (IOException e) {
            throw new ErrorDeDominio("Se corto la subida del archivo", e);
        }
    }

    private static final String LIMPIO = "sin-rastro";

    private static Map<String, String> metadatos(AmbitoArchivo ambito, String nombreOriginal) {
        var datos = new java.util.HashMap<String, String>();
        if (ambito.quitaElRastro()) {
            datos.put(LIMPIO, "1");
        }
        // El nombre original va como metadato, nunca como ruta; el de una foto de perfil no se guarda.
        if (ambito != AmbitoArchivo.PERFIL) {
            datos.put("nombre-original", seguro(nombreOriginal));
        }
        return datos;
    }

    private static boolean guardadoLimpio(StatObjectResponse info) {
        return info.userMetadata() != null && "1".equals(info.userMetadata().get(LIMPIO));
    }

    /** Limpiar es tenerlo entero en memoria: con lugar en el cupo hasta que se termine de entregar. */
    private ContenidoAlmacenado limpiadoAlEntregar(ClaveObjeto clave, long bytes) throws Exception {
        return cupo.paraEntregar(bytes, lugar -> {
            byte[] original = original(clave);
            String tipo = TipoPorContenido.detectar(original);
            byte[] limpio = sinRastro(original, tipo);
            return new ContenidoAlmacenado(
                    new FlujoConLugar(new ByteArrayInputStream(limpio), lugar), limpio.length, tipo);
        });
    }

    private void exigirSinRastro(ClaveObjeto clave, long bytes) throws Exception {
        var lugar = cupo.tomar(bytes);
        try {
            byte[] original = original(clave);
            if (!Arrays.equals(original, sinRastro(original, TipoPorContenido.detectar(original)))) {
                throw new IllegalStateException("lleva datos del telefono: se entrega por el servicio, limpio");
            }
        } finally {
            lugar.close();
        }
    }

    private InputStream abrir(ClaveObjeto clave) throws Exception {
        return cliente.getObject(GetObjectArgs.builder()
                .bucket(bucket)
                .object(clave.nombreEnBucket())
                .build());
    }

    private byte[] original(ClaveObjeto clave) throws Exception {
        try (InputStream datos = abrir(clave)) {
            return datos.readAllBytes();
        }
    }

    private static boolean quitaElRastro(ClaveObjeto clave) {
        return Arrays.stream(AmbitoArchivo.values())
                .filter(AmbitoArchivo::quitaElRastro)
                .anyMatch(a -> clave.ruta().startsWith(a.prefijo() + "/"));
    }

    /** AAC y Ogg salen iguales: la app graba M4A. */
    private static byte[] sinRastro(byte[] datos, String tipo) {
        return FotoSinRastro.esFoto(tipo)
                ? FotoSinRastro.limpiar(datos, tipo)
                : "audio/mp4".equals(tipo) ? AudioSinRastro.limpiar(datos) : datos;
    }

    private static String sha256(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 tiene que existir en cualquier JVM", e);
        }
    }

    /** Metadato de S3: ASCII imprimible y corto. */
    private static String seguro(String texto) {
        if (texto == null) {
            return "";
        }
        String limpio = new String(texto.getBytes(StandardCharsets.US_ASCII), StandardCharsets.US_ASCII)
                .replaceAll("[^A-Za-z0-9._-]", "_");
        return limpio.length() > 80 ? limpio.substring(0, 80) : limpio;
    }
}
