package bo.aportaya.notificaciones.dominio.puertos;

import java.util.Set;
import java.util.UUID;

/**
 * CU-181 · quienes permiten HOY los avisos comerciales en su telefono, preguntado a su dueno ({@code identidad}, pacto
 * {@code identidad-notificaciones-permisos-de-avisos-consulta.json}). La copia local sirve para armar el publico; antes de
 * mandar decide esta respuesta, porque un retiro puede estar demorado en la cola.
 */
public interface PermisosDeAvisosComerciales {

    /** El tope de personas por consulta del contrato. */
    int PERSONAS_POR_CONSULTA = 100;

    /**
     * De esas personas, las que lo permiten.
     *
     * @throws DuenoNoDisponible si no contesta: no se manda nada
     * @throws RespuestaFueraDeContrato si contesta algo que no se entiende: tampoco
     */
    Set<UUID> vigentes(Set<UUID> personas, UUID correlacion);
}
