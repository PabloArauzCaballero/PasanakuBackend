package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.dominio.DevolucionDelReclamo;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Doble declarado de {@code tarifas} (regla 65): contesta lo que la prueba cargo, no existe el resto, y se puede caer. */
final class DevolucionDelReclamoDeEnsayo implements DevolucionDelReclamo {

    private final Map<UUID, Devolucion> cargadas = new HashMap<>();
    boolean caido;
    int preguntas;

    void cargar(Devolucion devolucion) {
        cargadas.put(devolucion.id(), devolucion);
    }

    @Override
    public Respuesta ver(UUID devolucionId) {
        preguntas++;
        if (caido) {
            return Respuesta.noDisponible();
        }
        var hallada = cargadas.get(devolucionId);
        return hallada == null ? Respuesta.inexistente() : Respuesta.hallada(hallada);
    }
}
