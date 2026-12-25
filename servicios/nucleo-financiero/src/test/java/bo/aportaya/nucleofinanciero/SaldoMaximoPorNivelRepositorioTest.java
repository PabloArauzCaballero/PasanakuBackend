package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 92 · el maximo del nivel en la carga y en lo que otro manda. Los importes son sinteticos. */
class SaldoMaximoPorNivelRepositorioTest extends BaseDeSaldoMaximo {

    @Test
    @DisplayName(
            "la carga: rige el maximo del nivel, justo en el tope pasa, y el rechazo dice cuanto se puede cargar todavia")
    void carga() {
        maximo(NIVEL, "600.00");
        UUID cuenta = billeteraCon("500.00");

        var deMas = rechazo(() -> cargar(cuenta, "100.01"));
        assertThat(deMas.codigo().valor()).isEqualTo("AP-CU10-02");
        assertThat(deMas.getMessage()).contains("Hoy podes cargar hasta").contains("No se te cobro nada");
        assertThat(deMas.detalle()).containsEntry("disponible", "100.00").containsEntry("moneda", "BOB");

        assertThatCode(() -> cargar(cuenta, "100.00")).doesNotThrowAnyException();
        var lleno = rechazo(() -> cargar(cuenta, "0.01"));
        assertThat(lleno.getMessage()).contains("ya llego al maximo");
        assertThat(lleno.detalle()).containsEntry("disponible", "0.00");
    }

    @Test
    @DisplayName(
            "sin maximo configurado para el nivel no entra nada; si cambia el nivel rige el nuevo desde la siguiente")
    void nivel() {
        UUID cuenta = billeteraCon("0.00");
        UUID otra = billeteraCon("100.00");
        dslFixtura.execute("DELETE FROM catalogo.limite_operativo_billetera WHERE concepto = 'SALDO_MAXIMO'");
        assertThat(rechazo(() -> cargar(cuenta, "1.00")).codigo().valor()).isEqualTo("AP-CU40-01");
        esElDeSiempre(rechazo(() -> transferir(otra, cuenta, "1.00")));

        maximo(NIVEL, "50.00");
        maximo("AMPLIADA", "500.00");
        assertThat(rechazo(() -> cargar(cuenta, "51.00")).codigo().valor()).isEqualTo("AP-CU10-02");
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET nivel_debida_diligencia = 'AMPLIADA' WHERE id = ?",
                cuenta);
        fixtura.limite("RECARGA", "AMPLIADA", "MES", new java.math.BigDecimal("1000.00"), null);
        assertThatCode(() -> cargar(cuenta, "51.00")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName(
            "lo que otro manda: justo en el tope entra; de mas no mueve nada, y lo que ya prometio una carga cuenta")
    void recibe() {
        maximo(NIVEL, "600.00");
        UUID envia = billeteraCon("400.00");
        UUID recibe = billeteraCon("500.00");

        esElDeSiempre(rechazo(() -> transferir(envia, recibe, "100.01")));
        assertThat(saldo(envia)).isEqualByComparingTo("400.00");
        assertThat(saldo(recibe)).isEqualByComparingTo("500.00");
        cargar(recibe, "60.00");
        esElDeSiempre(rechazo(() -> transferir(envia, recibe, "40.01")));
        transferir(envia, recibe, "40.00");
        assertThat(saldo(recibe)).isEqualByComparingTo("540.00");
    }
}
