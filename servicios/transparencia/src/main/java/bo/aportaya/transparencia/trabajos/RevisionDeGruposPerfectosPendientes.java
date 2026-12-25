package bo.aportaya.transparencia.trabajos;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.aplicacion.RevisarGruposPerfectosPendientes;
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
 * El disparador de {@link RevisarGruposPerfectosPendientes}. <b>No decide nada</b>: arma la traza, llama al caso de uso y
 * deja constancia. Cada hora: un expediente dura dias, y una vuelta atrasada solo demora el logro.
 *
 * <p>El lock ahorra trabajo, no da la correccion. Visibilidad (96.7.4): una linea por vuelta, tambien si no hizo nada, y los
 * medidores {@code aportaya.transparencia.grupo_perfecto_pendientes.vueltas{resultado}}, {@code …ultimo_exito_epoch_segundos}
 * y {@code …edad_mas_vieja_segundos}, que dice si alguno quedo esperando de mas.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.logros.grupo-perfecto.revision-habilitada",
        havingValue = "true",
        matchIfMissing = true)
public class RevisionDeGruposPerfectosPendientes {

    private static final Logger LOG = LoggerFactory.getLogger(RevisionDeGruposPerfectosPendientes.class);
    static final String METRICA = "aportaya.transparencia.grupo_perfecto_pendientes";

    private final RevisarGruposPerfectosPendientes revisar;
    private final Reloj reloj;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final AtomicLong ultimoExito = new AtomicLong();
    private final AtomicLong edadMasVieja = new AtomicLong();

    public RevisionDeGruposPerfectosPendientes(
            RevisarGruposPerfectosPendientes revisar, Reloj reloj, MeterRegistry metricas) {
        this.revisar = revisar;
        this.reloj = reloj;
        this.vueltasOk = vueltas("ok", metricas);
        this.vueltasError = vueltas("error", metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
        metricas.gauge(METRICA + ".edad_mas_vieja_segundos", edadMasVieja);
    }

    private static Counter vueltas(String resultado, MeterRegistry metricas) {
        return Counter.builder(METRICA + ".vueltas")
                .tag("resultado", resultado)
                .description("Vueltas de la revision de grupos perfectos pendientes")
                .register(metricas);
    }

    @Scheduled(cron = "${aportaya.logros.grupo-perfecto.revision-cron:0 25 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(
            name = "transparencia-grupos-perfectos-pendientes",
            lockAtMostFor = "PT30M",
            lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put("trazaId", traza);
        try {
            var v = revisar.revisar(new Traza(traza));
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            edadMasVieja.set(v.edadDeLaMasVieja().toSeconds());
            LOG.info(
                    "grupos perfectos pendientes: {} otorgado(s), {} descartado(s), {} siguen, {} con error",
                    v.otorgados(),
                    v.descartados(),
                    v.siguen(),
                    v.conError());
        } catch (RuntimeException fallo) {
            // La vuelta siguiente retoma: lo que no se resolvio sigue pendiente.
            vueltasError.increment();
            LOG.warn(
                    "la revision de grupos perfectos pendientes fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove("trazaId");
        }
    }
}
