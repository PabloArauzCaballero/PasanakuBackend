package bo.aportaya.publicidad.trabajos;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import java.time.Duration;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-160 5a · termina el pago de las entregas que se confirmaron con nucleo caido. Sin esto el negocio entrego y la
 * retencion podia vencer sin que nadie le pagara. Un solo ejecutor entre replicas (ShedLock); la logica vive en
 * {@link CU139ComprarAAliado#retomarPagos}.
 */
@Component
public class ReintentoDePagos {

    private static final Logger BITACORA = LoggerFactory.getLogger(ReintentoDePagos.class);
    private static final int POR_CORRIDA = 50;

    private final CU139ComprarAAliado compras;
    private final Duration antiguedad;

    public ReintentoDePagos(
            CU139ComprarAAliado compras,
            @Value("${aportaya.publicidad.entrega.reintento-antiguedad}") Duration antiguedad) {
        this.compras = compras;
        this.antiguedad = antiguedad;
    }

    @Scheduled(fixedDelayString = "${aportaya.publicidad.entrega.reintento-intervalo}")
    @SchedulerLock(name = "publicidad.reintento-de-pagos", lockAtMostFor = "PT10M")
    public void correr() {
        int pagadas = compras.retomarPagos(antiguedad, POR_CORRIDA);
        if (pagadas > 0) {
            BITACORA.info("entregas confirmadas que se terminaron de pagar: {}", pagadas);
        }
    }
}
