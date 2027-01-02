package bo.aportaya.notificaciones.trabajos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes;
import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes.Estado;
import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes.Resumen;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Las medidas que mira ALR-87: solo una vuelta limpia cuenta como buena. */
class TrabajoDeRecordatoriosDeAportesTest {

    private final RecordatoriosDeAportes recordatorios = mock(RecordatoriosDeAportes.class);
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private final TrabajoDeRecordatoriosDeAportes trabajo =
            new TrabajoDeRecordatoriosDeAportes(recordatorios, "America/La_Paz", metricas);

    private double medida(String nombre) {
        var medidor = metricas.find("aportaya.notificaciones.recordatorios." + nombre);
        var gauge = medidor.gauge();
        return gauge != null ? gauge.value() : medidor.counter().count();
    }

    private void vuelta(Estado estado, int conGruposCaido, int fallos) {
        when(recordatorios.ejecutar(any(), any())).thenReturn(new Resumen(estado, 1, 0, 0, conGruposCaido, fallos, 0));
        trabajo.recordar();
    }

    @Test
    @DisplayName("rechaza como buena una vuelta cortada, sin escalera, con fallos o que revienta (cuenta mal puesta)")
    void soloLaLimpiaMueveElUltimoExito() {
        vuelta(Estado.CORTADO, 0, 0);
        vuelta(Estado.SIN_ESCALERA, 0, 0);
        vuelta(Estado.COMPLETO, 2, 1);
        when(recordatorios.ejecutar(any(), any())).thenThrow(new IllegalStateException("sin credencial"));
        trabajo.recordar();

        assertThat(medida("ultimo_exito_epoch_segundos")).isNaN();
        assertThat(medida("cortadas")).isEqualTo(2);
        assertThat(medida("fallos")).isEqualTo(3);
    }

    @Test
    @DisplayName("una vuelta limpia mueve el ultimo exito")
    void laLimpia() {
        vuelta(Estado.COMPLETO, 0, 0);

        assertThat(medida("ultimo_exito_epoch_segundos")).isPositive();
    }

    @Test
    @DisplayName(
            "una fila de la escalera rechazada y los titulares que faltan se ven, y la vuelta no cuenta como buena")
    void loQueSeNota() {
        when(recordatorios.ejecutar(any(), any())).thenReturn(new Resumen(Estado.COMPLETO, 4, 0, 3, 0, 0, 1));

        trabajo.recordar();

        assertThat(medida("ultimo_exito_epoch_segundos")).isNaN();
        assertThat(medida("ultimo_rechazo_epoch_segundos")).isPositive();
        assertThat(medida("sin_titular")).isEqualTo(3);
    }
}
