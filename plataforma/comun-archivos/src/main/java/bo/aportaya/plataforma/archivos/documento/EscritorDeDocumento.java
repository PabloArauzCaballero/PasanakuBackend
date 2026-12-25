package bo.aportaya.plataforma.archivos.documento;

import java.io.OutputStream;

/** Un formato de archivo. Escribe y no cierra la salida: es de quien la abrio. */
public interface EscritorDeDocumento {

    /** @return lo que hace falta para dejar rastro de lo entregado */
    Resumen escribir(Documento documento, Filas filas, OutputStream salida);

    /** @param huella SHA-256, en hexadecimal, de los bytes escritos */
    record Resumen(long filas, long bytes, String huella) {}
}
