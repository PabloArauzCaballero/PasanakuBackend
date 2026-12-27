package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.trabajos.DespachoDeLaCola;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.lang.reflect.Method;
import java.time.Duration;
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
    @DisplayName(
            "concurrencia: el trabajo de despacho es programado, con un solo dueño entre réplicas (ShedLock) y apagado salvo que se encienda")
    void esUnTrabajoProgramadoConCandado() throws NoSuchMethodException {
        Method despachar = DespachoDeLaCola.class.getMethod("despachar");

        assertThat(despachar.getAnnotation(Scheduled.class).fixedDelayString())
                .isEqualTo("${aportaya.envios.despacho.intervalo}");
        assertThat(despachar.getAnnotation(SchedulerLock.class).name()).isEqualTo("notificaciones.cola-envio.despacho");
        assertThat(despachar.getAnnotation(SchedulerLock.class).lockAtMostFor()).isEqualTo("PT5M");
        ConditionalOnProperty encendido = DespachoDeLaCola.class.getAnnotation(ConditionalOnProperty.class);
        assertThat(encendido.name()).containsExactly("aportaya.envios.despacho.habilitado");
        assertThat(encendido.havingValue()).isEqualTo("true");
    }

    @Test
    @DisplayName(
            "concurrencia: R9-09 · una configuración en la que la vuelta no cabe en el candado, o el lote no cabe en la"
                    + " reserva, o la reserva no supera el tiempo máximo del proveedor, no arranca")
    void laConfiguracionQuePermiteElDobleEnvioNoArranca() {
        // La de application.yml: 4 × 30 × 2 s = 240 s < PT5M y 30 × 2 s < PT2M.
        new DespachoDeLaCola(loteCU, 30, Duration.ofSeconds(2), Duration.ofMinutes(2), new SimpleMeterRegistry());

        assertThatThrownBy(() -> new DespachoDeLaCola(
                        loteCU, 50, Duration.ofSeconds(2), Duration.ofMinutes(2), new SimpleMeterRegistry()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("candado PT5M");
        assertThatThrownBy(() -> new DespachoDeLaCola(
                        loteCU, 30, Duration.ofSeconds(2), Duration.ofSeconds(30), new SimpleMeterRegistry()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("reserva PT30S");
        assertThatThrownBy(() -> new bo.aportaya.notificaciones.aplicacion.CU83DespacharLote(
                        null,
                        null,
                        null,
                        null,
                        null,
                        UMBRAL_DE_SALUD,
                        Duration.ofMinutes(60),
                        Duration.ofSeconds(2),
                        Duration.ofSeconds(2),
                        adaptador,
                        new org.springframework.jdbc.support.JdbcTransactionManager(),
                        bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.RespaldoAlResolver.NINGUNO,
                        MedicionDePrueba.nueva()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("debe superar");
    }
}
