package bo.aportaya.grupos.trabajos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PrecalentamientoDelAltaTest {

    private static final int INTENTOS = 3;

    private final HechosDeOtrosServicios afuera = mock(HechosDeOtrosServicios.class);
    private final CU20CrearGrupo alta = mock(CU20CrearGrupo.class);
    private final PrecalentamientoDelAlta precalentamiento =
            new PrecalentamientoDelAlta(afuera, alta, "GENERAL", "GRUPO_PASANAKU", INTENTOS, Duration.ZERO);

    @Test
    @DisplayName("con todo arriba recorre las lecturas una vez y nunca crea un grupo")
    void unaVuelta() {
        when(afuera.etapasDe(anyCollection())).thenReturn(Optional.of(Map.of()));

        assertThat(precalentamiento.insistir()).isTrue();

        verify(alta, times(1)).yaCreado(any(), any());
        verify(afuera, times(1)).tarifarioVigente("GENERAL");
        verify(afuera, times(1)).licenciaHabilita("GRUPO_PASANAKU");
        verify(afuera, times(1)).nivelDeKyc(any());
        verify(afuera, times(1)).contactoSuprimido(any(), org.mockito.ArgumentMatchers.eq("INVITACION_GRUPO"), any());
        verify(alta, never()).ejecutar(any(), any());
    }

    @Test
    @DisplayName("transparencia arranca despues: insiste y termina en el ultimo intento permitido")
    void arrancaDespues() {
        when(afuera.etapasDe(anyCollection()))
                .thenReturn(Optional.empty())
                .thenThrow(new IllegalStateException("todavia no"))
                .thenReturn(Optional.of(Map.of()));

        assertThat(precalentamiento.insistir()).isTrue();

        verify(afuera, times(INTENTOS)).etapasDe(anyCollection());
    }

    @Test
    @DisplayName("si nadie contesta se rinde tras los intentos, sin propagar la falla")
    void nadieContesta() {
        when(alta.yaCreado(any(), any())).thenThrow(new IllegalStateException("sin base"));
        when(afuera.nivelDeKyc(any())).thenThrow(new IllegalStateException("sin identidad"));
        when(afuera.etapasDe(anyCollection())).thenReturn(Optional.empty());

        assertThat(precalentamiento.insistir()).isFalse();

        verify(afuera, times(INTENTOS)).etapasDe(anyCollection());
    }
}
