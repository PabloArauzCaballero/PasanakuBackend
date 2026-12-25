package bo.aportaya.publicidad.socios.dominio;

import java.util.UUID;

/** Una foto de un producto (CU-147): la portada (la pieza de la publicacion) o una adicional. */
public record FotoDelProducto(
        UUID id,
        boolean portada,
        String objeto,
        String textoAlternativo,
        String estadoModeracion,
        String motivoRechazo) {

    /** Un producto recien creado tiene la pieza de portada pero todavia no un archivo. */
    public boolean conArchivo() {
        return !ProductoDelSocio.SIN_IMAGEN.equals(objeto);
    }
}
