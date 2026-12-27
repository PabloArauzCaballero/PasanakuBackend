package bo.aportaya.plataforma.dominio;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * Leer un archivo recibido sin pedirlo de un solo golpe (condicion 127). Java copia cada lectura de disco a memoria nativa
 * del mismo tamano, que no cuenta contra su tope y se queda con el hilo: con archivos de 10 MB, el contenedor se llenaba.
 */
public final class LecturaPorTramos {

    static final int TRAMO = 64 * 1024;

    private LecturaPorTramos() {}

    /** Todo el contenido de uno que se sabe cuanto pesa. Si trae menos, lo que trae; si trae mas, es un error. */
    public static byte[] todo(InputStream entrada, long bytes) throws IOException {
        try (entrada) {
            byte[] datos = new byte[Math.toIntExact(bytes)];
            int leidos = 0;
            while (leidos < datos.length) {
                int n = entrada.read(datos, leidos, Math.min(TRAMO, datos.length - leidos));
                if (n < 0) {
                    return Arrays.copyOf(datos, leidos);
                }
                leidos += n;
            }
            if (entrada.read() >= 0) {
                throw new IOException("el archivo trae mas de lo que dice pesar");
            }
            return datos;
        }
    }

    /** Hasta {@code tope} bytes de uno que no se sabe cuanto pesa. */
    public static byte[] hasta(InputStream entrada, int tope) throws IOException {
        try (var porTramos = new PorTramos(entrada)) {
            return porTramos.readNBytes(tope);
        }
    }

    private static final class PorTramos extends FilterInputStream {
        PorTramos(InputStream entrada) {
            super(entrada);
        }

        @Override
        public int read(byte[] destino, int desde, int cuantos) throws IOException {
            return super.read(destino, desde, Math.min(TRAMO, cuantos));
        }
    }
}
