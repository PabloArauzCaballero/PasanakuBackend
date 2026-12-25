package bo.aportaya.erp;

import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoAlmacenado;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.archivos.TipoPorContenido;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** DOBLE declarado del almacen (regla 65): en memoria, con las validaciones reales de la plataforma y un corte a pedido. */
class AlmacenDeEnsayo implements AlmacenDeArchivos {

    final Map<String, byte[]> objetos = new ConcurrentHashMap<>();
    boolean caido;

    @Override
    public ArchivoGuardado guardar(ContenidoEntrante contenido, AmbitoArchivo ambito, DestinoDeObjeto destino) {
        cortar();
        try {
            byte[] datos = contenido.datos().readNBytes((int) ambito.tamanoMaximo() + 1);
            ambito.exigirQueQuepa(datos.length);
            String tipo = TipoPorContenido.detectar(datos);
            ambito.exigirTipoAdmitido(tipo);
            var clave = new ClaveObjeto(
                    "s3",
                    ambito.prefijo() + "/" + destino.carpeta() + "/" + destino.etiqueta() + "-" + UUID.randomUUID());
            objetos.put(clave.toString(), datos);
            return new ArchivoGuardado(clave, huella(datos), tipo, datos.length);
        } catch (IOException e) {
            throw new ErrorDeDominio("Se corto la subida del archivo", e);
        }
    }

    @Override
    public ContenidoAlmacenado leer(ClaveObjeto clave) {
        cortar();
        byte[] datos = objetos.get(clave.toString());
        return new ContenidoAlmacenado(new ByteArrayInputStream(datos), datos.length, "application/pdf");
    }

    @Override
    public List<ClaveObjeto> listar(AmbitoArchivo ambito, String carpeta) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String urlTemporal(ClaveObjeto clave, Duration vigencia) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void marcarDeBaja(ClaveObjeto clave, String motivo) {
        throw new UnsupportedOperationException();
    }

    static String huella(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private void cortar() {
        if (caido) {
            throw new ErrorDeDominio(
                    "No pudimos guardar el archivo. Probá de nuevo.", new IOException("sin respuesta"));
        }
    }
}
