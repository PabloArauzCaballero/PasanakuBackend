package bo.aportaya.publicidad.trabajos;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicInteger;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-167 5a y CU-139 · termina las compras que quedaron a medias: entregas confirmadas sin pagar, cancelaciones sin
 * liberar y compras que nunca supieron si su saldo se aparto. Un solo ejecutor entre replicas (ShedLock); la logica vive en
 * {@link CU139ComprarAAliado#retomar}.
 */
@Component
public class ReintentoDePagos {

    private static final Logger BITACORA = LoggerFactory.getLogger(ReintentoDePagos.class);
    private static final int POR_CORRIDA = 50;

    private final CU139ComprarAAliado compras;
    private final MeterRegistry metricas;
    private final AtomicInteger trabadas = new AtomicInteger();

    public ReintentoDePagos(CU139ComprarAAliado compras, MeterRegistry metricas) {
        this.compras = compras;
        this.metricas = metricas;
    }

    /** Sin candado: cada replica mide lo mismo de la base, asi que ninguna queda informando un numero viejo. */
    @Scheduled(fixedDelayString = "${aportaya.publicidad.entrega.reintento-intervalo}")
    public void medir() {
        trabadas.set(compras.trabadas());
        // Recien con la primera medicion: naciendo en 0, cada reinicio daba por resuelta una alarma que seguia activa.
        // Registrarla de nuevo devuelve la misma.
        Gauge.builder("aportaya.publicidad.compras.trabadas", trabadas, AtomicInteger::get)
                .description("Compras con plata apartada que ya no se arreglan solas: las tiene que mirar Operaciones")
                .register(metricas);
    }

    @Scheduled(fixedDelayString = "${aportaya.publicidad.entrega.reintento-intervalo}")
    @SchedulerLock(name = "publicidad.reintento-de-pagos", lockAtMostFor = "PT10M")
    public void correr() {
        int terminadas = compras.retomar(POR_CORRIDA);
        if (terminadas > 0) {
            BITACORA.info("compras a medias que se terminaron: {}", terminadas);
        }
    }
}
