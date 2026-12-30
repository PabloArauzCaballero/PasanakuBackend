package bo.aportaya.notificaciones.dominio.puertos;

import java.util.UUID;

/**
 * CU-52 y CU-53: los hechos de un reclamo no dicen de quien son (quien lea la mensajeria no puede saber quien reclamo). Para
 * avisar se le pregunta a {@code cumplimiento}.
 */
public interface DeQuienEsElReclamo {

    /**
     * @param agregadoId el reclamo, o la instancia superior
     * @throws DuenoNoDisponible si no se puede saber: el hecho se reintenta, no se pierde
     * @throws RespuestaFueraDeContrato si el dueño contesta otra cosa o dice que no existe
     */
    Reclamante de(UUID agregadoId, boolean esInstancia, UUID correlacion);

    record Reclamante(UUID usuarioId, String codigo) {}
}
