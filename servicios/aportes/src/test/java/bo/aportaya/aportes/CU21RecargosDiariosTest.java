package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.trabajos.RecargosDeMoraDiarios;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-21 · El disparo diario de los recargos. Corre con el contexto de SISTEMA, no con el de
 * un participante: es lo que hace de verdad el reloj, y es donde una politica de fila mal
 * escrita dejaria el trabajo sin ver ninguna vencida.
 */
class CU21RecargosDiariosTest extends BaseDeAportes {

    private final RecargosDeMoraDiarios trabajo = new RecargosDeMoraDiarios(cobroCU);

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private int recargosDe(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE tipo = 'RECARGO_MORA' AND obligacion_origen_id = ?",
                obligacionId);
    }

    @Test
    @DisplayName(
            "rls: el trabajo diario corre con contexto de sistema y ve la vencida · Entonces se crea un RECARGO_MORA")
    void correcto() {
        var obligacion = fixtura.obligacion(fixtura.usuario(), "500.00", -10);
        fixtura.politicaDeMora(obligacion.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");

        transaccion.executeWithoutResult(t -> trabajo.correr());

        assertThat(recargosDe(obligacion.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento: el trabajo corre dos veces el mismo día · Entonces sigue habiendo un solo recargo por atraso")
    void dosCorridasElMismoDia() {
        var obligacion = fixtura.obligacion(fixtura.usuario(), "500.00", -10);
        fixtura.politicaDeMora(obligacion.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");

        transaccion.executeWithoutResult(t -> trabajo.correr());
        transaccion.executeWithoutResult(t -> trabajo.correr());

        assertThat(recargosDe(obligacion.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza inventar un recargo: un grupo sin política de mora no genera nada y el trabajo no falla")
    void sinPolitica() {
        var obligacion = fixtura.obligacion(fixtura.usuario(), "500.00", -10);

        transaccion.executeWithoutResult(t -> trabajo.correr());

        assertThat(recargosDe(obligacion.id())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza: R-GRP-23 · con el tope en otra moneda la cuota en dolares no recibe recargo y la que sigue, en bolivianos, si")
    void elTopeEsDeOtraMoneda() {
        var enDolares = fixtura.obligacion(fixtura.usuario(), "5000.00", -10, "USD");
        fixtura.politicaDeMora(enDolares.grupoId(), 0, "PORCENTUAL", "3.00", "100.00", "BOB");
        var enBolivianos = fixtura.obligacion(fixtura.usuario(), "500.00", -10);
        fixtura.politicaDeMora(enBolivianos.grupoId(), 0, "PORCENTUAL", "3.00", "100.00", "BOB");

        transaccion.executeWithoutResult(t -> trabajo.correr());

        assertThat(recargosDe(enDolares.id())).isZero();
        assertThat(recargosDe(enBolivianos.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza: R-GRP-23 · la base no acepta una politica sin moneda, y la que esta en dolares recarga la cuota en dolares")
    void laPoliticaDiceSuMoneda() {
        var enDolares = fixtura.obligacion(fixtura.usuario(), "500.00", -10, "USD");
        fixtura.politicaDeMora(enDolares.grupoId(), 0, "PORCENTUAL", "3.00", "100.00", "USD");

        transaccion.executeWithoutResult(t -> trabajo.correr());

        assertThat(recargosDe(enDolares.id())).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> fixtura.politicaDeMora(enDolares.grupoId(), 0, "FIJO", "10.00", "100.00", null))
                .hasMessageContaining("ck_politica_mora_con_moneda");
    }

    @Test
    @DisplayName(
            "cuadre: D34 (c) · una cuota que el fondo YA cubrio no recibe el recargo de aportes: ese recargo lo carga garantia a la deuda con el fondo, asi que NUNCA son dos")
    void unaCuotaCubiertaPorElFondoNoRecibeElRecargoDeAportes() {
        var obligacion = fixtura.obligacion(fixtura.usuario(), "500.00", -10);
        fixtura.politicaDeMora(obligacion.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = 'CUBIERTO_POR_GARANTIA', monto_cubierto_garantia = monto_esperado WHERE id = ?",
                obligacion.id());

        transaccion.executeWithoutResult(t -> trabajo.correr());
        transaccion.executeWithoutResult(t -> trabajo.correr());

        assertThat(recargosDe(obligacion.id())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza: D34 · la base rechaza que los recargos de una cuota sumen mas que la cuota (R-GRP-22, art. 534)")
    void laBaseNoDejaQueElRecargoSuperLaCuota() {
        var obligacion = fixtura.obligacion(fixtura.usuario(), "500.00", -10);
        fixtura.politicaDeMora(obligacion.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        transaccion.executeWithoutResult(t -> trabajo.correr());
        assertThat(recargosDe(obligacion.id())).isEqualTo(1);

        // Limite: exactamente la cuota entra; un centavo mas, no.
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_esperado = 500.00 WHERE tipo = 'RECARGO_MORA' AND obligacion_origen_id = ?",
                obligacion.id());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE aportes.obligacion_aporte SET monto_esperado = 500.01 WHERE tipo = 'RECARGO_MORA' AND obligacion_origen_id = ?",
                        obligacion.id()))
                .hasMessageContaining("R-GRP-22");
    }
}
