package bo.aportaya.plataforma.archivos;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** Un MP4 es una lista de cajas, y algunas llevan otras adentro. Recorrerlas es lo comun de reconocer un audio y de limpiarlo. */
final class CajasMp4 {

    /** Un audio de telefono usa cuatro niveles. Con un tope, uno armado con miles no agota la pila. */
    private static final int HONDURA_MAXIMA = 8;

    /** Que hacer con cada caja: {@code true} para mirar lo que lleva adentro. */
    interface Visita {
        boolean entrar(String tipo, int inicio, int cuerpo, int fin);
    }

    private CajasMp4() {}

    /** @return falso si algun tamano no cierra, como en un archivo cortado. */
    static boolean recorrer(byte[] d, Visita visita) {
        return recorrer(d, 0, d.length, 1, visita);
    }

    private static boolean recorrer(byte[] d, int desde, int fin, int hondura, Visita visita) {
        if (hondura > HONDURA_MAXIMA) {
            return false;
        }
        int i = desde;
        while (i < fin) {
            if (fin - i < 8) {
                return false;
            }
            var caja = ByteBuffer.wrap(d, i, fin - i).slice();
            long largo = caja.getInt(0) & 0xFFFFFFFFL;
            int cabecera = 8;
            if (largo == 1) {
                if (fin - i < 16) {
                    return false;
                }
                largo = caja.getLong(8);
                cabecera = 16;
            } else if (largo == 0) {
                largo = fin - i; // la ultima caja puede decir «hasta el final»
            }
            if (largo < cabecera || largo > fin - i) {
                return false;
            }
            int siguiente = i + (int) largo;
            String tipo = new String(d, i + 4, 4, StandardCharsets.US_ASCII);
            if (visita.entrar(tipo, i, i + cabecera, siguiente)
                    && !recorrer(d, i + cabecera, siguiente, hondura + 1, visita)) {
                return false;
            }
            i = siguiente;
        }
        return true;
    }
}
