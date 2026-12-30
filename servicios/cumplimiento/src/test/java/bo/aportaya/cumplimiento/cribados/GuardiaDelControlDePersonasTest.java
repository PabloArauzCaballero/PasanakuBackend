package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDelCribado;
import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasNoConfigurada;
import bo.aportaya.cumplimiento.cribados.infraestructura.GuardiaDelControlDePersonas;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** El interruptor: encendido exige las tres fuentes; apagado arranca, y donde es exigido queda dicho. */
class GuardiaDelControlDePersonasTest {

    private final ControlDePersonas control = mock(ControlDePersonas.class);
    private final PersonasDeIdentidad sinIdentidad = mock(PersonasDeIdentidad.class);
    private final DocumentosEnKyc sinKyc = mock(DocumentosEnKyc.class);
    private final DoblesDelCribado fuentes = new DoblesDelCribado();

    private void arrancar(
            boolean encendido,
            FuenteDeListas listas,
            PersonasDeIdentidad identidad,
            DocumentosEnKyc kyc,
            String... perfiles) {
        arrancar(encendido, listas, identidad, kyc, CriteriosSinteticos.CRIBADO, perfiles);
    }

    private void arrancar(
            boolean encendido,
            FuenteDeListas listas,
            PersonasDeIdentidad identidad,
            DocumentosEnKyc kyc,
            CriteriosDelCribado criterios,
            String... perfiles) {
        var entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfiles);
        new GuardiaDelControlDePersonas(control, listas, identidad, kyc, criterios, entorno, encendido)
                .afterSingletonsInstantiated();
    }

    @Test
    @DisplayName("encendido sin fuentes no arranca y dice cuales faltan")
    void faltan() {
        assertThatThrownBy(() -> arrancar(true, new FuenteDeListasNoConfigurada(), sinIdentidad, sinKyc, "production"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContainingAll("la fuente de listas", "identidad", "kyc");
        assertThatThrownBy(
                        () -> arrancar(true, new FuenteDeListasDoble(true, "V", "", ""), fuentes, sinKyc, "production"))
                .hasMessageContaining("falta kyc.");
        when(sinKyc.configurado()).thenReturn(true);
        assertThatThrownBy(() -> arrancar(true, new FuenteDeListasDoble(true, "V", "", ""), fuentes, sinKyc, "staging"))
                .as("sin ese dato una renovacion se tomaria por un alta")
                .hasMessageContaining("falta la fecha de la primera aprobacion, que informa kyc.");
        when(sinKyc.informaLaPrimeraAprobacion()).thenReturn(true);
        assertThatThrownBy(
                        () -> arrancar(true, new FuenteDeListasDoble(true, "V", "", ""), fuentes, sinKyc, "production"))
                .as("sin la clave toda alta quedaria frenada")
                .hasMessageContaining("falta la clave de las huellas de documento en kyc.");
        verify(control, never()).alArrancar(anyBoolean(), anyBoolean());
    }

    @Test
    @DisplayName(
            "encendido con las tres, arranca; apagado arranca sin ninguna, y es exigido salvo en local, pruebas o TEST")
    void arranca() {
        arrancar(true, new FuenteDeListasDoble(true, "V", "", ""), fuentes, fuentes, "production");
        verify(control).alArrancar(true, true);
        arrancar(false, new FuenteDeListasNoConfigurada(), sinIdentidad, sinKyc, "otro-nombre");
        verify(control).alArrancar(false, true);
        arrancar(false, new FuenteDeListasNoConfigurada(), sinIdentidad, sinKyc, "staging");
        verify(control).alArrancar(false, false);
        assertThat(ControlDePersonas.loQueFalta(new FuenteDeListasDoble(true, "V", "", ""), fuentes, fuentes))
                .isEmpty();
    }

    @Test
    @DisplayName("encendido sin la configuracion reservada no arranca y la nombra; apagado arranca")
    void sinConfiguracionReservada() {
        var listas = new FuenteDeListasDoble(true, "V", "", "");
        assertThatThrownBy(() ->
                        arrancar(true, listas, fuentes, fuentes, CriteriosSinteticos.SIN_CONFIGURAR, "production"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContainingAll("la configuracion reservada", "CRIBADO_CRITERIOS_UMBRAL_SIMILITUD");
        verify(control, never()).alArrancar(anyBoolean(), anyBoolean());
        arrancar(false, listas, fuentes, fuentes, CriteriosSinteticos.SIN_CONFIGURAR, "production");
        verify(control).alArrancar(false, true);
    }
}
