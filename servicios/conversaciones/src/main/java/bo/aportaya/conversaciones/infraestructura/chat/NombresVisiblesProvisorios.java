package bo.aportaya.conversaciones.infraestructura.chat;

import bo.aportaya.conversaciones.dominio.puertos.NombresVisibles;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * DOBLE DECLARADO de {@link NombresVisibles} (L1-A6, regla 65): identidad todavia no publica el contrato del nombre
 * visible (C7), asi que el chat muestra «Cliente» a todos. Es el nivel «desconocido» del contrato: nunca expone un
 * dato de contacto. Cuando exista el contrato, se reemplaza por el adaptador HTTP; queda registrado en el REPORTE.
 */
@Component
public class NombresVisiblesProvisorios implements NombresVisibles {

    static final String SIN_NOMBRE = "Cliente";

    @Override
    public String nombreVisible(UUID usuarioId) {
        return SIN_NOMBRE;
    }
}
