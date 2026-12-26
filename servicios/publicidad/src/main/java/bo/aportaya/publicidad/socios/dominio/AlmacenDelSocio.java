package bo.aportaya.publicidad.socios.dominio;

/**
 * Puerto del almacen privado de objetos para lo que sube el socio o el operador (ADR-034): documentos del expediente,
 * planillas y ZIP del catalogo, imagenes de producto. Guarda bytes YA validados (tipo real y tamano los decide
 * {@link TipoRealDeArchivo} antes) y devuelve la clave del objeto, nunca una URL publica. Los objetos no se sobrescriben.
 *
 * <p>Brecha L1-B2: {@code AmbitoArchivo} de plataforma no tiene ambito para estos archivos (10 MB, CSV/XLSX/ZIP, WebP);
 * este puerto vive en publicidad sobre la MISMA configuracion {@code aportaya.archivos.*}. Sin almacen configurado, el
 * adaptador falla cerrado ({@link AlmacenNoDisponible}, 503).
 */
public interface AlmacenDelSocio {

    /** Guarda en {@code carpeta} y devuelve la clave del objeto. */
    String guardar(String carpeta, byte[] datos, String tipoMime);

    /** Lo mismo con un contenido que se va escribiendo: no hace falta tenerlo entero en memoria. */
    String guardarEscribiendo(String carpeta, Escritura contenido, String tipoMime);

    byte[] leer(String claveObjeto);

    /** Quien escribe el contenido del objeto. */
    @FunctionalInterface
    interface Escritura {
        void en(java.io.OutputStream salida) throws java.io.IOException;
    }

    /** El almacen no esta configurado o no respondio. */
    class AlmacenNoDisponible extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public AlmacenNoDisponible(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }

    /** El almacen contesto que ese objeto no esta: no es una caida, y reintentar no lo va a traer. */
    class ArchivoInexistente extends AlmacenNoDisponible {
        private static final long serialVersionUID = 1L;

        public ArchivoInexistente(Throwable causa) {
            super("el objeto no esta en el almacen", causa);
        }
    }
}
