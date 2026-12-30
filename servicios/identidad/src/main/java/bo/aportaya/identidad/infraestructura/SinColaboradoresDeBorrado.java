package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.BorradoDeDatos.Respuesta;
import bo.aportaya.identidad.dominio.puertos.BorradoDeArchivos;
import bo.aportaya.identidad.dominio.puertos.ImpedimentosDeBorrado;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Mientras los demas servicios no contesten y plataforma no borre versiones, falla cerrado: nadie contesta (no se borra) y
 * ningun archivo se da por borrado.
 */
@Component
public class SinColaboradoresDeBorrado implements ImpedimentosDeBorrado, BorradoDeArchivos {

    @Override
    public Map<String, Respuesta> consultar(UUID usuarioId) {
        return Map.of();
    }

    @Override
    public void borrarTodasLasVersiones(String clave) {
        throw new IllegalStateException("Todavia no hay quien borre todas las versiones de un archivo");
    }
}
