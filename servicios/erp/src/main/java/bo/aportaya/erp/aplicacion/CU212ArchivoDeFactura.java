package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.infraestructura.ArchivosDeFacturaRepositorio.Archivo;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-212 · El archivo de una factura de proveedor (R-CTB-58): el papel que respalda la compra.
 *
 * <p>**Primero el archivo, despues la fila**: al reves, un corte dejaria una fila que apunta a nada. Si la fila no entra,
 * queda un objeto sin dueno, que no se le muestra a nadie. Sin transaccion aca a proposito: subir no tiene que ocupar una
 * conexion de la base; las cortas son de {@link RegistroDeArchivosDeFactura}.
 */
@Service
public class CU212ArchivoDeFactura {

    private final AlmacenDeArchivos almacen;
    private final RegistroDeArchivosDeFactura registro;

    public CU212ArchivoDeFactura(AlmacenDeArchivos almacen, RegistroDeArchivosDeFactura registro) {
        this.almacen = almacen;
        this.registro = registro;
    }

    public List<ArchivoSubido> subir(UUID facturaId, InputStream contenido, long bytes, ContextoSesion ctx) {
        registro.exigirQueAdmita(facturaId, ctx);
        ArchivoGuardado guardado = guardar(facturaId, contenido, bytes);
        return publicos(registro.anotar(facturaId, guardado, ctx));
    }

    public List<ArchivoSubido> listar(UUID facturaId, ContextoSesion ctx) {
        return publicos(registro.listar(facturaId, ctx));
    }

    /** Entero o nada: si lo guardado ya no da su huella, no se entrega. El que se entrega deja su rastro. */
    public Descarga descargar(UUID facturaId, UUID archivoId, ContextoSesion ctx) {
        var pedido = registro.paraDescargar(facturaId, archivoId, ctx);
        byte[] datos = leer(pedido.archivo());
        if (!huella(datos).equals(pedido.archivo().hash())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(212, 4), "El archivo guardado ya no es el que se subio: no se entrega.");
        }
        registro.dejarRastro(archivoId, ctx);
        return new Descarga(
                pedido.numeroFactura(),
                pedido.archivo().tipo(),
                pedido.archivo().hash(),
                datos);
    }

    /** Lo que se cuenta afuera: ni donde quedo ni su huella. */
    private static List<ArchivoSubido> publicos(List<Archivo> archivos) {
        return archivos.stream()
                .map(a -> new ArchivoSubido(a.id(), a.tipo(), a.bytes(), a.subidoEn()))
                .toList();
    }

    private ArchivoGuardado guardar(UUID facturaId, InputStream contenido, long bytes) {
        try {
            // El nombre que trae el archivo no se guarda: puede decir de quien es.
            return almacen.guardar(
                    new ContenidoEntrante(contenido, bytes, null),
                    AmbitoArchivo.FACTURA,
                    new DestinoDeObjeto(facturaId.toString(), "factura"));
        } catch (ErrorDeDominio e) {
            if (e.getCause() != null) {
                throw almacenCaido();
            }
            throw new ErrorDeNegocio(CodigoError.de(212, 2), "Tiene que ser un PDF, JPG o PNG de hasta 8 MB.");
        }
    }

    private byte[] leer(Archivo archivo) {
        try (InputStream datos = almacen.leer(ClaveObjeto.de(archivo.clave())).datos()) {
            return datos.readAllBytes();
        } catch (ErrorDeDominio | IOException e) {
            throw almacenCaido();
        }
    }

    private static ServicioNoDisponible almacenCaido() {
        return new ServicioNoDisponible(
                CodigoError.de(212, 5), "El almacen de archivos no contesta: proba de nuevo en un rato.", 30);
    }

    private static String huella(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 tiene que existir en cualquier JVM", e);
        }
    }

    public record ArchivoSubido(UUID id, String tipo, int bytes, OffsetDateTime subidoEn) {}

    public record Descarga(String numeroFactura, String tipo, String hash, byte[] contenido) {}
}
