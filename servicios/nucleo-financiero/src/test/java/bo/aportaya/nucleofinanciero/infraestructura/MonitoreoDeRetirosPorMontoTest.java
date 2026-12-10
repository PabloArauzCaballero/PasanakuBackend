package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H3.S5.M2 · la regla de monto que hoy hay cargada para el monitoreo de retiros. */
class MonitoreoDeRetirosPorMontoTest {

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName("correcto: por debajo del monto de alerta no hay alerta")
    void debajo() {
        var monitoreo = new MonitoreoDeRetirosPorMonto("5000.00");
        assertThat(monitoreo.evaluar(UUID.randomUUID(), bob("4999.99"))).isEmpty();
    }

    @Test
    @DisplayName("limite: exactamente el monto de alerta ya alerta, con el motivo cerrado del catalogo")
    void enElBorde() {
        var monitoreo = new MonitoreoDeRetirosPorMonto("5000.00");
        assertThat(monitoreo.evaluar(UUID.randomUUID(), bob("5000.00")))
                .get()
                .extracting(a -> a.motivo())
                .isEqualTo("ALERTA_DE_MONITOREO");
    }

    @Test
    @DisplayName(
            "invalido: sin monto cargado no hay regla de monto (no se inventa un umbral) y uno mal formado no arranca")
    void sinValor() {
        assertThat(new MonitoreoDeRetirosPorMonto("").evaluar(UUID.randomUUID(), bob("999999.00")))
                .isEmpty();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new MonitoreoDeRetirosPorMonto("mucho"))
                .isInstanceOf(NumberFormatException.class);
    }
}
