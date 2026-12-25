package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 119 · el tope de retiro por dia y por mes frena, contando lo ya pedido. */
class CU11TopeDelRetiroTest extends BaseDeBilletera {

    private EscenarioDeRetiro ana;

    @BeforeEach
    void topes() {
        fixtura.tipoDeCambioDeHoy();
        custodia.cumpleEncaje();
        fixtura.limite("RETIRO", "ESTANDAR", "DIA", new BigDecimal("1000.00"), 8);
        fixtura.limite("RETIRO", "ESTANDAR", "MES", new BigDecimal("2500.00"), null);
        ana = EscenarioDeRetiro.nuevo("9000.00");
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private String pedir(String clave, String monto) {
        try {
            ana.solicitar(clave, monto, "0.00");
            return "OK";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    private BigDecimal retenido() {
        return dslFixtura
                .fetchOne(
                        "SELECT COALESCE(SUM(monto), 0)::numeric(16,2) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ? AND estado = 'VIGENTE'",
                        ana.cuenta())
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName(
            "rechaza · dos retiros que juntos pasan el tope del dia: entra el primero; hasta el centavo exacto, si")
    void elSegundoNoEntra() {
        assertThat(pedir("a", "600.00")).isEqualTo("OK");
        assertThat(pedir("b", "600.00")).isEqualTo("AP-CU40-02");
        assertThat(pedir("c", "400.01")).isEqualTo("AP-CU40-02");
        assertThat(retenido()).isEqualByComparingTo("600.00");

        assertThat(pedir("d", "400.00")).isEqualTo("OK");
        assertThat(pedir("e", "0.01")).isEqualTo("AP-CU40-02");
        assertThat(pedir("a", "600.00"))
                .as("repetir el primero no es otro retiro")
                .isEqualTo("OK");
        assertThat(retenido()).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("concurrencia · diez retiros a la vez que juntos pasan el tope: entran seis, ni un centavo mas")
    void diezALaVez() {
        var todos = IntStream.range(0, 10)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> pedir("vez-" + i, "150.00")))
                .toList();
        var salidas = todos.stream().map(CompletableFuture::join).toList();

        assertThat(salidas).filteredOn("OK"::equals).hasSize(6);
        assertThat(salidas).filteredOn(s -> !"OK".equals(s)).containsOnly("AP-CU40-02");
        assertThat(retenido()).isEqualByComparingTo("900.00");
    }
}
