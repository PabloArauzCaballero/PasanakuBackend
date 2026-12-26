package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 92 · lo que otro manda, para quien envia. Los importes son sinteticos. */
class CU12SaldoMaximoPorNivelTest extends BaseDeSaldoMaximo {

    @Test
    @DisplayName(
            "Dada una persona a la que la transferencia le haría pasar el saldo máximo de su nivel · Cuando se la envían · Entonces se rechaza con AP-CU12-03, igual que a una billetera congelada, y no se mueve saldo")
    void indistinguible() {
        maximo(NIVEL, "600.00");
        UUID envia = billeteraCon("400.00");
        UUID llena = billeteraCon("600.00");
        UUID congelada = billeteraCon("0.00");
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'CONGELADA' WHERE id = ?", congelada);

        esElDeSiempre(rechazo(() -> transferir(envia, llena, "10.00")));
        esElDeSiempre(rechazo(() -> transferir(envia, congelada, "10.00")));
        // Con un importe que no tiene, las dos contestan lo mismo: su propio saldo, antes que nada del otro.
        for (UUID destino : new UUID[] {llena, congelada}) {
            assertThat(rechazo(() -> transferir(envia, destino, "400.01"))
                            .codigo()
                            .valor())
                    .isEqualTo("AP-CU12-01");
        }
    }

    @Test
    @DisplayName(
            "Dada una persona que prueba importes hacia la misma billetera · Cuando llega al tope de rechazos · Entonces se le rechaza cualquier importe por un rato, con el mismo texto")
    void intentos() {
        maximo(NIVEL, "600.00");
        UUID curioso = billeteraCon("400.00");
        UUID otro = billeteraCon("400.00");
        UUID recibe = billeteraCon("500.00");
        UUID tercera = billeteraCon("0.00");

        for (String monto : new String[] {"400.00", "300.00", "200.00"}) {
            esElDeSiempre(rechazo(() -> transferir(curioso, recibe, monto)));
        }
        assertThat(rechazosAnotados(curioso, recibe)).isEqualTo(3);
        esElDeSiempre(rechazo(() -> transferir(curioso, recibe, "1.00")));
        assertThat(rechazosAnotados(curioso, recibe)).isEqualTo(3);

        assertThatCode(() -> transferir(otro, recibe, "1.00")).doesNotThrowAnyException();
        assertThatCode(() -> transferir(curioso, tercera, "1.00")).doesNotThrowAnyException();
        assertThat(saldo(curioso)).isEqualByComparingTo("399.00");
    }

    @Test
    @DisplayName(
            "Dada una transferencia rechazada · Cuando se repite la misma con su clave · Entonces contesta lo mismo y cuenta una sola vez, y con otro importe cuenta aparte")
    void laMismaCuentaUnaVez() {
        maximo(NIVEL, "600.00");
        UUID envia = billeteraCon("400.00");
        UUID recibe = billeteraCon("500.00");

        for (int vez = 0; vez < 6; vez++) {
            esElDeSiempre(rechazo(() -> transferir(transferencias, "la-misma", envia, recibe, "200.00")));
        }
        assertThat(rechazosAnotados(envia, recibe)).isEqualTo(1);

        // Que ahora entre no cambia la respuesta de esa transferencia: repetirla no sirve para enterarse.
        maximo(NIVEL, "900.00");
        esElDeSiempre(rechazo(() -> transferir(transferencias, "la-misma", envia, recibe, "200.00")));
        maximo(NIVEL, "600.00");
        esElDeSiempre(rechazo(() -> transferir(transferencias, "la-misma", envia, recibe, "150.00")));
        assertThat(rechazosAnotados(envia, recibe)).isEqualTo(2);

        assertThatCode(() -> transferir(envia, recibe, "50.00")).doesNotThrowAnyException();
        assertThat(saldo(recibe)).isEqualByComparingTo("550.00");
    }
}
