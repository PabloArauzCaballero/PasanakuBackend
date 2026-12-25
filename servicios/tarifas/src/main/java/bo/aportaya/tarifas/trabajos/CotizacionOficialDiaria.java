package bo.aportaya.tarifas.trabajos;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.aplicacion.CargarTipoDeCambioOficial;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * El disparador diario de {@link CargarTipoDeCambioOficial} (D29). <b>No decide nada</b>: arma la traza, llama al caso
 * de uso y deja constancia. Corre dos veces al dia (la segunda es el reintento de la primera y no hace nada si la
 * cotizacion ya esta cargada): una vuelta que falla no inventa valor alguno y la cotizacion anterior sigue valiendo
 * hasta que venza.
 *
 * <p><b>Alerta.</b> Cada vuelta fallida deja una linea {@code ERROR} con el prefijo {@code ALERTA}, suma
 * {@code aportaya.tarifas.tipo_cambio_bcb.alertas} y no mueve {@code ...ultimo_exito_epoch_segundos}: una regla de
 * monitoreo sobre cualquiera de los dos avisa. Visibilidad (96.7.4): una linea por vuelta y los medidores
 * {@code ...vueltas{resultado}}, {@code ...alertas} y {@code ...ultimo_exito_epoch_segundos}. Solo la clase del fallo y
 * su motivo (que nunca trae el cuerpo de la pagina): ningun dato de personas (90.2.1).
 */
@Component
@ConditionalOnProperty(name = "aportaya.tarifas.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class CotizacionOficialDiaria {

    private static final Logger LOG = LoggerFactory.getLogger(CotizacionOficialDiaria.class);

    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.tarifas.tipo_cambio_bcb";

    private final CargarTipoDeCambioOficial carga;
    private final Reloj reloj;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter alertas;
    private final AtomicLong ultimoExito = new AtomicLong();

    public CotizacionOficialDiaria(CargarTipoDeCambioOficial carga, Reloj reloj, MeterRegistry metricas) {
        this.carga = carga;
        this.reloj = reloj;
        this.vueltasOk = Counter.builder(METRICA + ".vueltas")
                .tag("resultado", "ok")
                .description("Vueltas de la descarga de la cotizacion oficial del BCB")
                .register(metricas);
        this.vueltasError = Counter.builder(METRICA + ".vueltas")
                .tag("resultado", "error")
                .description("Vueltas de la descarga de la cotizacion oficial del BCB")
                .register(metricas);
        this.alertas = Counter.builder(METRICA + ".alertas")
                .description("Vueltas que no pudieron cargar la cotizacion oficial y piden revision")
                .register(metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.tarifas.tipo-cambio.bcb.cron:0 0 8,12 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "tarifas-tipo-cambio-bcb", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            var resultado = carga.cargar(new Traza(traza));
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            LOG.info(
                    "D29 · cotizacion oficial del BCB: {} ({})",
                    resultado.guardado(),
                    resultado.cotizacion().detalle());
        } catch (RuntimeException fallo) {
            // No se inventa nada: la cotizacion cargada antes sigue valiendo hasta vencer, y la conversion se rechaza
            // si vence. Solo la clase y el motivo, nunca el cuerpo de la pagina.
            vueltasError.increment();
            alertas.increment();
            LOG.error(
                    "ALERTA D29 · no se pudo cargar la cotizacion oficial del BCB ({}): {}",
                    fallo.getClass().getSimpleName(),
                    fallo.getMessage());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }
}
