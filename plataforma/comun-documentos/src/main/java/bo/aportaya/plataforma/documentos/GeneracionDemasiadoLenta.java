package bo.aportaya.plataforma.documentos;

import java.time.Duration;

/** No termino a tiempo y se corto, sin escribir nada: un pedido no puede quedarse con el turno de los demas. */
public class GeneracionDemasiadoLenta extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public GeneracionDemasiadoLenta(Duration maximo) {
        super("El documento no se genero en " + maximo.toSeconds()
                + " segundos: partilo por meses o bajalo completo en CSV.");
    }
}
