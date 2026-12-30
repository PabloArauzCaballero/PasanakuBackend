package bo.aportaya.notificaciones.dominio.puertos;

import java.util.List;
import java.util.UUID;

/**
 * CU-34: a quienes les va a regir un tarifario nuevo (decision del 2026-12-30): personas con la billetera activa a las que ese
 * precio les va a tocar, no quienes estan en grupos que conservan el anterior. Lo saben los servicios dueños de la billetera y
 * del grupo; aca solo se pregunta, por paginas.
 */
public interface PersonasALasQueLesRige {

    /**
     * @param desde {@code null} para la primera pagina; despues, el {@code siguiente} de la anterior
     * @param limite maximo de personas por pagina
     * @throws DuenoNoDisponible si no se puede saber: se reintenta, nunca se inventa la lista
     */
    Pagina pagina(UUID tarifarioId, String desde, int limite, UUID correlacion);

    /** @param siguiente {@code null} en la ultima pagina */
    record Pagina(List<UUID> personas, String siguiente) {
        public Pagina {
            personas = List.copyOf(personas);
            if (siguiente != null && (siguiente.isBlank() || personas.isEmpty())) {
                throw new IllegalStateException("Una pagina vacia o sin marca no puede anunciar otra");
            }
        }
    }
}
