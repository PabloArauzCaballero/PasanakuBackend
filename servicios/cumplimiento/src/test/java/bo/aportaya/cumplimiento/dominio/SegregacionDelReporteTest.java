package bo.aportaya.cumplimiento.dominio;

import static bo.aportaya.cumplimiento.dominio.SegregacionDelReporte.Resultado.APROBADOR_DESCONOCIDO;
import static bo.aportaya.cumplimiento.dominio.SegregacionDelReporte.Resultado.APROBADOR_ES_EL_GENERADOR;
import static bo.aportaya.cumplimiento.dominio.SegregacionDelReporte.Resultado.GENERADOR_DESCONOCIDO;
import static bo.aportaya.cumplimiento.dominio.SegregacionDelReporte.Resultado.PERMITIDA;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** F1.L4.M07 · R-SEG-04 en los tres niveles (regla 65): correcto, limite (NULL) e invalido (mismo actor). */
class SegregacionDelReporteTest {

    private static final UUID GENERADOR = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    private static final UUID OTRA_PERSONA = UUID.fromString("00000000-0000-0000-0000-00000000a002");

    @Test
    @DisplayName("Correcto · otra persona aprueba")
    void otraPersonaAprueba() {
        assertThat(SegregacionDelReporte.evaluar(GENERADOR, OTRA_PERSONA)).isEqualTo(PERMITIDA);
    }

    @Test
    @DisplayName("Limite · generador NULL no demuestra segregacion: se rechaza")
    void generadorNuloFallaCerrado() {
        assertThat(SegregacionDelReporte.evaluar(null, OTRA_PERSONA)).isEqualTo(GENERADOR_DESCONOCIDO);
    }

    @Test
    @DisplayName("Invalido · el mismo actor genera y aprueba")
    void mismoActor() {
        assertThat(SegregacionDelReporte.evaluar(GENERADOR, GENERADOR)).isEqualTo(APROBADOR_ES_EL_GENERADOR);
    }

    @Test
    @DisplayName("Invalido · aprobador sin identidad")
    void aprobadorNulo() {
        assertThat(SegregacionDelReporte.evaluar(GENERADOR, null)).isEqualTo(APROBADOR_DESCONOCIDO);
        assertThat(SegregacionDelReporte.evaluar(null, null)).isEqualTo(APROBADOR_DESCONOCIDO);
    }
}
