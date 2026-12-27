package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.SequenceInputStream;
import java.util.Optional;

/** Mira de que tipo es una imagen por su cabecera, sin cargarla, y la deja entera para entregarla. */
record ImagenAbierta(AlmacenDelSocio.Abierto abierto, String tipo) {

    private static final int CABECERA = 16;

    /** Vacio, y cerrada, si no es una imagen. */
    static Optional<ImagenAbierta> de(AlmacenDelSocio.Abierto original) {
        boolean entregada = false;
        try {
            byte[] cabecera = original.datos().readNBytes(CABECERA);
            var tipo = TipoRealDeArchivo.de(cabecera).filter(t -> t.startsWith("image/"));
            if (tipo.isEmpty()) {
                return Optional.empty();
            }
            var entera = new SequenceInputStream(new ByteArrayInputStream(cabecera), original.datos());
            entregada = true;
            return Optional.of(new ImagenAbierta(new AlmacenDelSocio.Abierto(entera, original.bytes()), tipo.get()));
        } catch (IOException cortado) {
            throw new AlmacenDelSocio.AlmacenNoDisponible("la lectura del objeto se corto", cortado);
        } finally {
            if (!entregada) {
                cerrar(original);
            }
        }
    }

    private static void cerrar(AlmacenDelSocio.Abierto original) {
        try {
            original.datos().close();
        } catch (IOException sinRemedio) {
            // ya se esta saliendo por otra falla o sin imagen: no hay nada que hacer con esta
        }
    }
}
