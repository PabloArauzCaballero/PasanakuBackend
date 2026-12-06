package bo.aportaya.conversaciones.chat;

import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoAlmacenado;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.archivos.TipoPorContenido;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * DOBLE DECLARADO de {@link AlmacenDeArchivos} (MinIO, ADR-034) para las pruebas: MinIO real no se puede bajar en este
 * entorno (L1-A5, regla 65). Hace lo mismo que el adaptador S3 en lo que el chat consume: tope y tipo del ambito,
 * SHA-256, clave opaca {@code s3://chat/<conversacion>/adjunto-<uuid>}, URL temporal y baja. Tres niveles: correcto
 * (guarda y da URL), limite (los topes exactos) e invalido ({@link #caer()}: el almacen no responde).
 */
final class AlmacenDeEnsayo implements AlmacenDeArchivos {

    final Map<String, byte[]> objetos = new ConcurrentHashMap<>();
    final Map<String, String> deBaja = new ConcurrentHashMap<>();
    private volatile boolean caido;

    static ObjectProvider<AlmacenDeArchivos> proveedor(AlmacenDeArchivos almacen) {
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("almacen", almacen);
        return fabrica.getBeanProvider(AlmacenDeArchivos.class);
    }

    void caer() {
        caido = true;
    }

    @Override
    public ArchivoGuardado guardar(ContenidoEntrante contenido, AmbitoArchivo ambito, DestinoDeObjeto destino) {
        exigirArriba();
        byte[] datos;
        try {
            datos = contenido.datos().readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String tipo = TipoPorContenido.detectar(Arrays.copyOf(datos, Math.min(datos.length, 12)));
        ambito.exigirTipoAdmitido(tipo);
        ambito.exigirQueQuepa(datos.length, tipo);
        var clave = new ClaveObjeto(
                "s3", ambito.prefijo() + "/" + destino.carpeta() + "/" + destino.etiqueta() + "-" + UUID.randomUUID());
        objetos.put(clave.toString(), datos);
        return new ArchivoGuardado(clave, sha256(datos), tipo, datos.length);
    }

    @Override
    public List<ClaveObjeto> listar(AmbitoArchivo ambito, String carpeta) {
        exigirArriba();
        return objetos.keySet().stream()
                .filter(k -> k.startsWith("s3://" + ambito.prefijo() + "/" + carpeta))
                .map(ClaveObjeto::de)
                .toList();
    }

    @Override
    public ContenidoAlmacenado leer(ClaveObjeto clave) {
        exigirArriba();
        byte[] datos = objetos.get(clave.toString());
        return new ContenidoAlmacenado(new ByteArrayInputStream(datos), datos.length, "application/octet-stream");
    }

    @Override
    public String urlTemporal(ClaveObjeto clave, Duration vigencia) {
        exigirArriba();
        return "https://archivos.ejemplo.invalid/" + clave.nombreEnBucket() + "?vence=" + vigencia.toSeconds();
    }

    @Override
    public void marcarDeBaja(ClaveObjeto clave, String motivo) {
        exigirArriba();
        deBaja.put(clave.toString(), motivo);
    }

    private void exigirArriba() {
        if (caido) {
            throw new IllegalStateException("almacen de ensayo caido");
        }
    }

    private static String sha256(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
