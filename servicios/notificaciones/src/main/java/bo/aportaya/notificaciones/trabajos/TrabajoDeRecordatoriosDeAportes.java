package bo.aportaya.notificaciones.trabajos;

import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H1.S4.M3 (D-16) · dispara {@link RecordatoriosDeAportes} una vez por día, en la zona horaria de la plataforma. Una
 * sola réplica a la vez (ShedLock); aunque corrieran dos, la clave de cada aviso impide el duplicado. Corre como el
 * sistema, con una traza propia por vuelta (el contexto de actor viaja con el trabajo, regla 96.7.5).
 *
 * <p>APAGADO por omisión ({@code aportaya.notificaciones.recordatorios-de-aportes.habilitado}): aportes todavía no
 * expone {@code abiertas-por-vencimiento} ni hay escalera sembrada; encenderlo es decisión de despliegue.
 */
@Component
@ConditionalOnProperty(name = "aportaya.notificaciones.recordatorios-de-aportes.habilitado", havingValue = "true")
public class TrabajoDeRecordatoriosDeAportes {

    private static final Logger LOG = LoggerFactory.getLogger(TrabajoDeRecordatoriosDeAportes.class);

    private final RecordatoriosDeAportes recordatorios;
    private final ZoneId zona;

    public TrabajoDeRecordatoriosDeAportes(
            RecordatoriosDeAportes recordatorios, @Value("${aportaya.zona-horaria}") String zona) {
        this.recordatorios = recordatorios;
        this.zona = ZoneId.of(zona);
    }

    @Scheduled(cron = "${aportaya.notificaciones.recordatorios-de-aportes.cron}", zone = "${aportaya.zona-horaria}")
    @SchedulerLock(name = "notificaciones.recordatorios-de-aportes", lockAtMostFor = "PT30M")
    public void recordar() {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        try {
            var resumen = recordatorios.ejecutar(LocalDate.now(zona), sistema);
            LOG.info("recordatorios de aportes: {}", resumen);
        } catch (RuntimeException fallo) {
            // Una vuelta caida no tumba el planificador: la proxima lo reintenta (lo ya avisado no se repite).
            LOG.error(
                    "recordatorios de aportes: la vuelta fallo ({})",
                    fallo.getClass().getSimpleName());
        }
    }
}
