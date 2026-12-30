package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.AvisoDeTarifarioModificado.EnPreaviso;
import bo.aportaya.notificaciones.dominio.puertos.PersonasALasQueLesRige;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Recorre la lista por tandas, fuera de la transaccion. Si se corta, la reentrega la repite sin avisar dos veces a nadie. */
@Component
public class RecorridoDelAvisoDeTarifario {

    static final int TANDA = 200;

    private final PersonasALasQueLesRige personas;
    private final AvisoDeTarifarioModificado avisos;

    public RecorridoDelAvisoDeTarifario(PersonasALasQueLesRige personas, AvisoDeTarifarioModificado avisos) {
        this.personas = personas;
        this.avisos = avisos;
    }

    /** @return {@code true} si salio ahora el aviso de que consta en todas las bandejas */
    public boolean recorrer(EnPreaviso cambio) {
        if (!cambio.seAvisa()) {
            return false;
        }
        Set<UUID> vistas = new HashSet<>();
        Set<String> marcas = new HashSet<>();
        int guardados = 0;
        String desde = null;
        do {
            var pagina = personas.pagina(cambio.tarifarioId(), desde, TANDA, cambio.correlacion());
            List<UUID> nuevas = new ArrayList<>(pagina.personas());
            nuevas.removeIf(persona -> !vistas.add(persona));
            if (!nuevas.isEmpty()) {
                guardados += avisos.tanda(cambio, nuevas);
            }
            desde = pagina.siguiente();
            if (desde != null && !marcas.add(desde)) {
                throw new IllegalStateException("La lista de personas vuelve sobre una pagina ya leida");
            }
        } while (desde != null);
        return avisos.cerrar(cambio, vistas, guardados);
    }
}
