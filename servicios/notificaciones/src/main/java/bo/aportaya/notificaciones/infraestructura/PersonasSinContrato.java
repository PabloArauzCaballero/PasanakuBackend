package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.PersonasALasQueLesRige;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Todavia no hay contrato que de esa lista (billetera activa en nucleo-financiero, tarifa congelada en grupos). Mientras no
 * exista, preguntar falla y el aviso no sale: el consumidor nace apagado.
 */
@Component
public class PersonasSinContrato implements PersonasALasQueLesRige {

    @Override
    public Pagina pagina(UUID tarifarioId, String desde, int limite, UUID correlacion) {
        throw new DuenoNoDisponible(
                "nucleo-financiero", "falta el contrato de las personas a las que les rige un tarifario");
    }
}
