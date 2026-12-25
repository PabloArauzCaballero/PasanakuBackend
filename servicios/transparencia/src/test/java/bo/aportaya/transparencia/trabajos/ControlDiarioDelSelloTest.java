package bo.aportaya.transparencia.trabajos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.transparencia.aplicacion.ControlDeAsientosSinSellar;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-72 · lo que el control deja a la vista, y que no poder preguntar nunca se lea como «todo sellado». */
class ControlDiarioDelSelloTest {

    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private final ControlDeAsientosSinSellar control = mock(ControlDeAsientosSinSellar.class);
    private final ControlDiarioDelSello trabajo = new ControlDiarioDelSello(control, Reloj.delSistema(), metricas);

    private double medida(String nombre) {
        return metricas.get(ControlDiarioDelSello.METRICA + nombre).gauge().value();
    }

    private double vueltas(String resultado) {
        var c = metricas.find(ControlDiarioDelSello.METRICA + ".vueltas")
                .tag("resultado", resultado)
                .counter();
        return c == null ? 0 : c.count();
    }

    @Test
    @DisplayName("cuenta los asientos sin sellar; al resolverse vuelve a cero")
    void cuenta() {
        when(control.revisar(any())).thenReturn(Optional.of(Map.of(UUID.randomUUID(), 2, UUID.randomUUID(), 1)));
        trabajo.correr();
        assertThat(medida(".asientos_sin_sellar")).isEqualTo(3);
        assertThat(medida(".ultimo_exito_epoch_segundos")).isPositive();
        when(control.revisar(any())).thenReturn(Optional.of(Map.of()));
        trabajo.correr();
        assertThat(medida(".asientos_sin_sellar")).isZero();
        assertThat(vueltas("ok")).isEqualTo(2);
    }

    @Test
    @DisplayName("si un dueno no contesta o algo falla: cuenta un error, no dice cero ni mueve el ultimo exito")
    void noSeSabe() {
        when(control.revisar(any())).thenReturn(Optional.empty());
        trabajo.correr();
        assertThat(medida(".ultimo_exito_epoch_segundos")).isNaN();
        assertThat(medida(".asientos_sin_sellar"))
                .as("sin haber mirado no se dice cero")
                .isNaN();
        when(control.revisar(any())).thenThrow(new IllegalStateException("base caida"));
        trabajo.correr();
        assertThat(vueltas("error")).isEqualTo(2);
        assertThat(vueltas("ok")).isZero();
    }
}
