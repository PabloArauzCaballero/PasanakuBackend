package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU46VerificarAlcance.EntradaAlcance;
import bo.aportaya.cumplimiento.aplicacion.CU46VerificarAlcance.SalidaAlcance;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-46 · la moneda del tope de monto del entorno de prueba (EJEC-7b, B-10, regla 91.1.2), contra la base real.
 *
 * <p>{@code entorno_prueba_regulado.moneda} es dato regulatorio: ninguna semilla la carga y no se supone BOB. Con
 * moneda, viaja la del entorno (USD, para que una moneda fija en el codigo falle); sin ella, viaja null.
 */
class CU46MonedaTest extends BaseDeCumplimiento {

    private static final String ALCANCE_COMPLETO = "[\"BILLETERA\",\"RECARGA\",\"RETIRO\",\"GRUPO_PASANAKU\"]";

    @AfterEach
    void devolverLaLicencia() {
        fixtura.restaurarLicencia();
    }

    private SalidaAlcance preguntar(String servicio) {
        return transaccion.execute(e -> alcanceCU.ejecutar(new EntradaAlcance(servicio, 0), contexto()));
    }

    @Test
    @DisplayName(
            "Dado un entorno de prueba con tope de monto en USD · Cuando se verifica el alcance de su servicio · Entonces los límites del sandbox traen el monto con su moneda USD")
    void topeConMoneda() {
        fixtura.licencia("OTORGADA", ALCANCE_COMPLETO, null);
        fixtura.sandbox("TRANSFERENCIA_P2P", 500, new BigDecimal("1000.00"), "USD");

        SalidaAlcance salida = preguntar("TRANSFERENCIA_P2P");

        assertThat(salida.via()).isEqualTo("SANDBOX");
        assertThat(salida.limitesSandbox().montoOperacion()).isEqualTo("1000.00");
        assertThat(salida.limitesSandbox().moneda()).isEqualTo("USD");
    }

    @Test
    @DisplayName(
            "Dado un entorno de prueba cuya moneda todavía no se cargó · Cuando se verifica el alcance de su servicio · Entonces el monto viaja con moneda nula y no se supone BOB")
    void topeSinMoneda() {
        fixtura.licencia("OTORGADA", ALCANCE_COMPLETO, null);
        fixtura.sandbox("TRANSFERENCIA_P2P", 500, new BigDecimal("1000.00"));

        SalidaAlcance salida = preguntar("TRANSFERENCIA_P2P");

        assertThat(salida.via()).isEqualTo("SANDBOX");
        assertThat(salida.limitesSandbox().montoOperacion()).isEqualTo("1000.00");
        assertThat(salida.limitesSandbox().moneda()).isNull();
    }
}
