package bo.aportaya.notificaciones.dominio.puertos;

import java.util.List;
import java.util.UUID;

/**
 * CU-98 · si una persona sigue teniendo alguno de esos permisos o cargos, preguntado a su dueno ({@code identidad},
 * pacto {@code identidad-notificaciones-permiso-vigente-consulta.json}) justo antes de mandar.
 */
public interface PermisosVigentes {

    /**
     * @throws DuenoNoDisponible si no contesta: no se manda nada
     * @throws RespuestaFueraDeContrato si contesta algo que no se entiende: tampoco
     */
    boolean tieneAlguno(UUID persona, List<String> permisos, UUID correlacion);
}
