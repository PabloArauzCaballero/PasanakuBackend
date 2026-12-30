package bo.aportaya.publicidad.trabajos;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * ALR-84 · correcciones aprobadas que {@code erp} no confirmo pasadas las horas configuradas, leidas de la base: un reinicio no
 * las calla. Mientras no se pudo leer, se conserva el ultimo valor.
 */
@Component
@ConditionalOnProperty(name = "aportaya.publicidad.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class MedidorDeCorreccionesSinConfirmar {

    static final String METRICA = "aportaya.publicidad.correcciones.sin_confirmar";

    private static final Logger LOG = LoggerFactory.getLogger(MedidorDeCorreccionesSinConfirmar.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a1c");

    private final ConsultarLiquidacionesPendientes consulta;
    private final int horas;
    private final AtomicInteger cuantas = new AtomicInteger();

    public MedidorDeCorreccionesSinConfirmar(
            ConsultarLiquidacionesPendientes consulta,
            MeterRegistry metricas,
            @Value("${aportaya.publicidad.trabajos.control-liquidaciones.horas-sin-confirmar:24}") int horas) {
        this.consulta = consulta;
        this.horas = horas;
        Gauge.builder(METRICA, cuantas, AtomicInteger::get).register(metricas);
    }

    @Scheduled(fixedDelayString = "${aportaya.publicidad.trabajos.correcciones-sin-confirmar.medicion:PT5M}")
    public void medir() {
        try {
            var proceso = ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString()));
            cuantas.set(consulta.correccionesSinConfirmar(horas, proceso).size());
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "ALR-84 · no se pudo medir las correcciones sin confirmar: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
