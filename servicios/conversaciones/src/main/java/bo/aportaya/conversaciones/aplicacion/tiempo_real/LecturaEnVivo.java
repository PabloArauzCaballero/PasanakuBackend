package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import java.util.List;
import java.util.UUID;

/**
 * El marco {@code leido} del socket (CU-153, R-CHT-04): marca la lectura de la persona hasta una secuencia y devuelve
 * las versiones de los eventos que eso produjo ({@code ENTREGADO} y, si nadie apago el visto, {@code VISTO}), para
 * avisarlos en vivo. Fuera de rango → {@code ErrorDeNegocio AP-CU153-03}.
 */
public interface LecturaEnVivo {

    List<Long> marcar(UUID usuarioId, UUID conversacionId, long hastaSecuencia, String correlacion);
}
