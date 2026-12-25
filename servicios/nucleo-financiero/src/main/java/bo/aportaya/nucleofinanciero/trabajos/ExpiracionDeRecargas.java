package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.CU10ExpirarRecargas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H3.S2.M2 · una orden de recarga que nadie pago no queda {@code PENDIENTE} para siempre.
 *
 * <p>Solo dispara {@link CU10ExpirarRecargas#expirarVencidas}: el cambio de estado y el evento {@code recarga_expirada}
 * son una sola transaccion y la precondicion va en el {@code UPDATE}, asi que dos replicas corriendo a la vez no
 * expiran dos veces la misma orden (la segunda no encuentra filas). Una orden que el banco confirmo justo antes del
 * vencimiento la acredita {@code acreditar}, que bloquea la fila; esta corrida no la pisa.
 */
@Component
public class ExpiracionDeRecargas {

    private static final Logger LOG = LoggerFactory.getLogger(ExpiracionDeRecargas.class);

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000012");

    private final CU10ExpirarRecargas expirarCU;

    public ExpiracionDeRecargas(CU10ExpirarRecargas expirarCU) {
        this.expirarCU = expirarCU;
    }

    @Scheduled(cron = "${aportaya.recarga.expiracion.cron:0 * * * * *}", zone = "America/La_Paz")
    public void correr() {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        try {
            int expiradas = expirarCU.expirarVencidas(sistema);
            if (expiradas > 0) {
                LOG.info("CU-10 expiracion · {} orden(es) de recarga vencida(s) pasaron a EXPIRADA", expiradas);
            }
        } catch (RuntimeException fallo) {
            // Un fallo no tumba el planificador: la proxima corrida lo reintenta. Sin datos de la orden en el log.
            LOG.error(
                    "CU-10 expiracion · la corrida fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
