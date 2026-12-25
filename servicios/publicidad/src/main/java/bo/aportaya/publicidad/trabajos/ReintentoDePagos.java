package bo.aportaya.publicidad.trabajos;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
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

    public ReintentoDePagos(CU139ComprarAAliado compras) {
        this.compras = compras;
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
