package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.trabajos.DespachoDeLaCola;
import java.lang.reflect.Method;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * B-25 · CU-83 tiene quien lo llame: {@link DespachoDeLaCola}, un trabajo programado con ShedLock, apagado por
 * omision. Que despacha las cuatro particiones con el rol real se prueba en {@code CU83VenenoRolRealTest}.
 */
class CU83DespachoDeLaColaTest extends BaseDeNotificaciones {

    @Test
    @DisplayName("concurrencia: el trabajo de despacho es programado, con un solo dueño entre réplicas (ShedLock) y apagado salvo que se encienda")
    void esUnTrabajoProgramadoConCandado() throws NoSuchMethodException {
        Method despachar = DespachoDeLaCola.class.getMethod("despachar");

        assertThat(despachar.getAnnotation(Scheduled.class).fixedDelayString())
                .isEqualTo("${aportaya.envios.despacho.intervalo}");
        assertThat(despachar.getAnnotation(SchedulerLock.class).name())
                .isEqualTo("notificaciones.cola-envio.despacho");
        ConditionalOnProperty encendido = DespachoDeLaCola.class.getAnnotation(ConditionalOnProperty.class);
        assertThat(encendido.name()).containsExactly("aportaya.envios.despacho.habilitado");
        assertThat(encendido.havingValue()).isEqualTo("true");
    }
}
