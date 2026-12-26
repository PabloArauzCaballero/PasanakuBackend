package bo.aportaya.plataforma.archivos;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ImagenSinMetadatos;

/** La foto como la puede ver otra persona: sin ubicacion ni datos del telefono, con su orientacion y sin recomprimir. */
public final class FotoSinRastro {

    private FotoSinRastro() {}

    public static boolean esFoto(String tipo) {
        return "image/jpeg".equals(tipo) || "image/png".equals(tipo) || "image/webp".equals(tipo);
    }

    /** @throws ErrorDeDominio si la foto no se puede leer por dentro: no se sabe que lleva, asi que no se entrega. */
    public static byte[] limpiar(byte[] datos, String tipo) {
        return ImagenSinMetadatos.de(datos, tipo)
                .orElseThrow(() -> new ErrorDeDominio("Ese archivo no es una foto que podamos abrir."));
    }
}
