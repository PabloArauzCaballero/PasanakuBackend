package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ALR-55 sobre la base real y con el rol que la consulta. Se mide por diferencia: otras pruebas dejan filas. */
class CU174AlarmaDePlataSinAcreditarTest extends BaseDeRecargaSinAcreditar {

    @Test
    @DisplayName("rechaza que una recarga cobrada quede en silencio: la alarma la cuenta hasta que se resuelve")
    void suenaHastaQueSeResuelve() {
        int antes = alarmaDeRecargas();
        UUID acreditada = vencida("90.00", Duration.ofHours(2));
        cobrada(acreditada, "90.00", ahora().minusMinutes(95));
        consulta().consultar(sistema, 10);
        assertThat(saldo()).isEqualTo(90);
        assertThat(alarmaDeRecargas())
                .as("la que se acredito no espera a nadie")
                .isEqualTo(antes);

        UUID orden = vencida("200.00", Duration.ofHours(3));
        cobrada(orden, "150.00", ahora().minusHours(2));
        assertThatThrownBy(() -> flujo.confirmar(orden, sistema)).isInstanceOf(ErrorDeNegocio.class);
        assertThat(alarmaDeRecargas()).isEqualTo(antes + 1);

        dslFixtura.execute(
                """
                UPDATE nucleo_financiero.recarga_sin_acreditar SET estado = 'ANULADA', resuelta_en = now()
                 WHERE orden_recarga_id = ?""",
                orden);
        assertThat(alarmaDeRecargas()).isEqualTo(antes);
    }
}
