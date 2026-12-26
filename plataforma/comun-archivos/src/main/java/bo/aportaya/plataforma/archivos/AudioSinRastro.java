package bo.aportaya.plataforma.archivos;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;

/**
 * Borra de un M4A (iPhone o Android) lo que cuenta de quien lo grabo: la ubicacion, el modelo del telefono y las etiquetas viven en las cajas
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
        boolean cierra = CajasMp4.recorrer(d, (tipo, inicio, cuerpo, fin) -> {
            if (SE_BORRAN.contains(tipo)) {
                System.arraycopy(LIBRE, 0, d, inicio + 4, LIBRE.length);
                Arrays.fill(d, cuerpo, fin, (byte) 0);
            }
            return CONTIENEN_OTRAS.contains(tipo);
        });
        if (!cierra) {
            throw new ErrorDeDominio("El audio esta danado: no lo podemos abrir.");
        }
        return d;
    }
}
