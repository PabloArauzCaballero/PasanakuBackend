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
        try {
            byte[] cabecera = original.datos().readNBytes(CABECERA);
            var tipo = TipoRealDeArchivo.de(cabecera).filter(t -> t.startsWith("image/"));
            if (tipo.isEmpty()) {
                original.datos().close();
                return Optional.empty();
            }
            var entera = new SequenceInputStream(new ByteArrayInputStream(cabecera), original.datos());
            return Optional.of(new ImagenAbierta(new AlmacenDelSocio.Abierto(entera, original.bytes()), tipo.get()));
        } catch (IOException cortado) {
            throw new AlmacenDelSocio.AlmacenNoDisponible("la lectura del objeto se corto", cortado);
        }
    }
}
