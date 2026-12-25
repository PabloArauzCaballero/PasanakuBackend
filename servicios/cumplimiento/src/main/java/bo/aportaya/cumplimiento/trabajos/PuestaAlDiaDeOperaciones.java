package bo.aportaya.cumplimiento.trabajos;

import bo.aportaya.cumplimiento.aplicacion.PonerAlDiaOperacionesUif;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.LibroNoDisponible;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * El disparador de {@link PonerAlDiaOperacionesUif}. No decide nada. Corre en cada replica sin candado: repetir una
 * operacion no duplica nada. Lo que quede sin evaluar lo cuenta la alarma ALR-07, no esta bitacora.
 */
@Component
@ConditionalOnProperty(
        name = "cumplimiento.umbrales-uif.consumo.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class PuestaAlDiaDeOperaciones {

    private static final Logger LOG = LoggerFactory.getLogger(PuestaAlDiaDeOperaciones.class);

    private final PonerAlDiaOperacionesUif ponerAlDia;

    public PuestaAlDiaDeOperaciones(PonerAlDiaOperacionesUif ponerAlDia) {
        this.ponerAlDia = ponerAlDia;
    }

    @Scheduled(
            initialDelayString = "${cumplimiento.umbrales-uif.cada}",
            fixedDelayString = "${cumplimiento.umbrales-uif.cada}")
    public void correr() {
        try {
            var salida = ponerAlDia.ejecutar();
            if (salida.fallidas() > 0) {
                LOG.warn("puesta al dia de operaciones: {} sin evaluar, se reintentan", salida.fallidas());
            }
        } catch (LibroNoDisponible caido) {
            LOG.warn("puesta al dia de operaciones: {}; se reintenta", caido.getMessage());
        }
    }
}
