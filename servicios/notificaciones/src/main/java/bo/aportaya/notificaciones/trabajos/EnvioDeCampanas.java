package bo.aportaya.notificaciones.trabajos;

import bo.aportaya.notificaciones.aplicacion.CU181EnviarCampanaPush;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-181 · el trabajador de las campanas push. Apagado por omision, como el de CU-83: encenderlo es una decision de
 * despliegue. El candado evita trabajo doble; que no haya dos avisos lo sostiene la base, no el candado.
 */
@Component
@ConditionalOnProperty(name = "aportaya.notificaciones.campanas.habilitado", havingValue = "true")
public class EnvioDeCampanas {

    private final CU181EnviarCampanaPush envio;
    private final int lote;

    public EnvioDeCampanas(CU181EnviarCampanaPush envio, @Value("${aportaya.notificaciones.campanas.lote}") int lote) {
        this.envio = envio;
        this.lote = lote;
    }

    @Scheduled(fixedDelayString = "${aportaya.notificaciones.campanas.intervalo}")
    @SchedulerLock(name = "notificaciones.campanas-push", lockAtMostFor = "PT5M")
    public void vuelta() {
        envio.prepararLasQueTocan();
        envio.enviarLote(lote);
    }
}
