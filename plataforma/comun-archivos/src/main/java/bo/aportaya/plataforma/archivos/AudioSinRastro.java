package bo.aportaya.plataforma.archivos;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;

/**
 * Borra de un M4A lo que cuenta de quien lo grabo: la ubicacion, el modelo del telefono y las etiquetas viven en las cajas
 * {@code udta}, {@code meta} y {@code uuid}. Cada una se vuelve espacio libre del MISMO tamano, en cero: si se quitaran, las
 * posiciones del sonido que guarda {@code moov} quedarian corridas y el audio no se oiria.
 */
public final class AudioSinRastro {

    private static final Set<String> SE_BORRAN = Set.of("udta", "meta", "uuid", "free", "skip");
    private static final Set<String> CONTIENEN_OTRAS = Set.of("moov", "trak", "moof", "traf");
    private static final byte[] LIBRE = "free".getBytes(StandardCharsets.US_ASCII);

    private AudioSinRastro() {}

    /** @throws ErrorDeDominio si la estructura no cierra: no se sabe que lleva, asi que no se entrega. */
    public static byte[] limpiar(byte[] datos) {
        byte[] d = datos.clone();
        if (!recorrer(d, 0, d.length)) {
            throw new ErrorDeDominio("El audio esta danado: no lo podemos abrir.");
        }
        return d;
    }

    private static boolean recorrer(byte[] d, int desde, int fin) {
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
            String tipo = new String(d, i + 4, 4, StandardCharsets.US_ASCII);
            int siguiente = i + (int) largo;
            if (SE_BORRAN.contains(tipo)) {
                System.arraycopy(LIBRE, 0, d, i + 4, LIBRE.length);
                Arrays.fill(d, i + cabecera, siguiente, (byte) 0);
            } else if (CONTIENEN_OTRAS.contains(tipo) && !recorrer(d, i + cabecera, siguiente)) {
                return false;
            }
            i = siguiente;
        }
        return true;
    }
}
