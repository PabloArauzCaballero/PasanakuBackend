package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-UIF-23 · la medida no depende de la hora en que se cargo la cotizacion. Valores sinteticos. */
class MedicionConOtraCotizacionRepositorioTest extends EscenarioDeCorreccion {

    @Test
    @DisplayName("si mientras tanto llego la oficial, se vuelve a medir con la oficial")
    void conLaOficial() {
        cotizacion("2026-11-10", "0.70");
        UUID una = cargar("700.00", "BOB", 0);
        cotizacion("2026-11-10", "10.00", "BCB");
        corregir("2026-11-10", "7.00");
        puestaAlDia().ejecutar();
        assertThat(medidas(una)).containsExactly("1000.00 -> 70.00");
    }

    @Test
    @DisplayName("la oficial del dia llega despues de medir: la medida no depende de la hora en que se cargo")
    void llegaLaDelDia() {
        // Domingo 1 de noviembre: se mide con la del viernes hasta que aparece una de ese mismo dia.
        cotizacion("2026-10-30", "10.00", "BCB");
        UUID temprana = cargar("9000.00", "BOB", -9);
        assertThat(registradas("PCC-01")).isEmpty();
        cotizacion("2026-11-01", "9.00", "BCB");
        UUID tarde = confirmar("RETIRO", "4.50", "BOB", mediodia(-9).plusHours(2));
        avisar(tarde);
        puestaAlDia().ejecutar();
        assertThat(medidas(temprana)).containsExactly("900.00 -> 1000.00");
        assertThat(registradas("PCC-01")).contains(temprana);
        assertThat(faltantes()).isZero();
        assertThat(puestaAlDia().ejecutar().corregidas()).isZero();
    }

    @Test
    @DisplayName("la oficial llega despues de una manual: rige y se vuelve a medir; si vale lo mismo, no se toca nada")
    void llegaLaOficial() {
        cotizacion("2026-11-10", "8.00");
        cotizacion("2026-11-12", "7.00");
        UUID una = cargar("700.00", "BOB", 0);
        UUID otra = cargar("700.00", "BOB", 2);
        cotizacion("2026-11-10", "7.00", "BCB");
        cotizacion("2026-11-12", "7.00", "BCB");
        assertThat(puestaAlDia().ejecutar().corregidas()).isEqualTo(1);
        assertThat(medidas(una)).containsExactly("87.50 -> 100.00");
        assertThat(medidas(otra)).isEmpty();
    }

    @Test
    @DisplayName("una cotizacion de un dia posterior a la operacion no la vuelve a medir")
    void laPosteriorNoCuenta() {
        cotizacion("2026-11-10", "7.00", "BCB");
        UUID una = cargar("700.00", "BOB", 0);
        cotizacion("2026-11-11", "14.00", "BCB");
        assertThat(puestaAlDia().ejecutar().corregidas()).isZero();
        assertThat(medidas(una)).isEmpty();
    }
}
