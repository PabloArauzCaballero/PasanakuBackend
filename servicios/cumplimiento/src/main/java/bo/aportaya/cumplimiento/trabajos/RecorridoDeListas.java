package bo.aportaya.cumplimiento.trabajos;

import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPendientes;
import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPersonas;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas.ListasNoDisponibles;
import bo.aportaya.cumplimiento.cribados.dominio.FuentesDelCribado.NoDisponible;
import java.util.function.IntSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** El disparador de {@link CribarPendientes} y {@link CribarPersonas}. No decide nada; correr en dos replicas a la vez no duplica cribados. */
@Component
@ConditionalOnProperty(name = "cumplimiento.cribado.recorrido.habilitado", havingValue = "true", matchIfMissing = true)
public class RecorridoDeListas {

    private static final Logger LOG = LoggerFactory.getLogger(RecorridoDeListas.class);

    private final CribarPendientes pendientes;
    private final CribarPersonas personas;
    private final boolean conPersonas;

    public RecorridoDeListas(
            CribarPendientes pendientes,
            CribarPersonas personas,
            @Value("${cumplimiento.cribado.personas.habilitado}") boolean conPersonas) {
        this.conPersonas = conPersonas;
        if (!conPersonas) {
            LOG.warn("cribado de personas APAGADO: solo se criban socios y beneficiarios finales");
        }
        this.pendientes = pendientes;
        this.personas = personas;
    }

    @Scheduled(
            initialDelayString = "${cumplimiento.cribado.recorrido.cada}",
            fixedDelayString = "${cumplimiento.cribado.recorrido.cada}")
    public void correr() {
        // Cada parte por separado: que falle una no deja sin hacer las otras. Primero, quien esta esperando su alta.
        if (conPersonas) {
            intentar("personas en espera", personas::pedidas);
        }
        intentar("beneficiarios finales", pendientes::beneficiarios);
        if (conPersonas) {
            intentar("todas las personas", personas::todas);
            intentar("coincidencias por aplicar", personas::aplicar);
        }
    }

    private static void intentar(String que, IntSupplier parte) {
        try {
            int hechos = parte.getAsInt();
            if (hechos > 0) {
                LOG.info("cribado de {}: {}", que, hechos);
            }
        } catch (ListasNoDisponibles | NoDisponible caida) {
            LOG.warn("cribado de {}: una fuente no esta disponible; se reintenta", que);
        }
    }
}
