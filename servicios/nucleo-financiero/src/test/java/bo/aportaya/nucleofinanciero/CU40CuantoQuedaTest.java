package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** CU-40 · el rechazo por limite le dice a quien pide cuanto puede todavia, por HTTP y con el rol real de la base. */
@ExtendWith(OutputCaptureExtension.class)
class CU40CuantoQuedaTest extends BaseDeTransferenciaConfirmada {

    private Http pedirRetiro(UUID destino, String monto) {
        UUID clave = UUID.randomUUID();
        return retirar(destino, monto, clave, evidencia(destino, monto, clave));
    }

    private Http mandar(String monto) {
        UUID clave = UUID.randomUUID();
        return transferir(monto, clave, evidencia(destino(), monto, clave, UUID.randomUUID()));
    }

    @Test
    @DisplayName(
            "rechaza · dice cuanto queda como dato, decimal exacto en cadena y con su moneda; pedir justo eso entra, y despues queda 0.00")
    void queda() {
        fixtura.limite("RETIRO", "ESTANDAR", "DIA", new BigDecimal("500.10"), null);
        UUID destino = cuentaDeCobroLista();

        var pasado = pedirRetiro(destino, "500.11");
        assertThat(pasado.estado()).as(pasado.crudo()).isEqualTo(422);
        assertThat(pasado.codigo()).isEqualTo("AP-CU40-02");
        assertThat(pasado.json().path("detalle").toString())
                .contains("\"disponible\":\"500.10\"", "\"moneda\":\"BOB\"");

        var justo = pedirRetiro(destino, "500.10");
        assertThat(justo.estado()).as(justo.crudo()).isEqualTo(201);
        assertThat(pedirRetiro(destino, "20.00")
                        .json()
                        .at("/detalle/disponible")
                        .asText())
                .isEqualTo("0.00");
    }

    @Test
    @DisplayName("rechaza · es el limite de quien paga: el de quien recibe no frena ni se cuenta")
    void soloElPropio() {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET nivel_debida_diligencia = 'SIMPLIFICADA' WHERE id = ?",
                suBilletera);
        fixtura.limite("TRANSFERENCIA", "SIMPLIFICADA", "DIA", new BigDecimal("120.00"), null);
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "DIA", new BigDecimal("500.00"), null);

        var pasado = mandar("500.01");
        assertThat(pasado.codigo()).as(pasado.crudo()).isEqualTo("AP-CU40-02");
        assertThat(pasado.json().at("/detalle/disponible").asText()).isEqualTo("500.00");
        assertThat(pasado.crudo()).doesNotContain("120.00", suBilletera.toString());
        assertThat(mandar("200.00").estado()).isEqualTo(201);
    }

    @Test
    @DisplayName(
            "rechaza · el importe no queda en la bitacora, y el texto tampoco lo dice (el evento: CU40EventoDeRechazoTest)")
    void sinRastroDelImporte(CapturedOutput salida) {
        fixtura.limite("RETIRO", "ESTANDAR", "DIA", new BigDecimal("437.29"), null);

        var pasado = pedirRetiro(cuentaDeCobroLista(), "438.31");

        assertThat(pasado.json().at("/detalle/disponible").asText()).isEqualTo("437.29");
        assertThat(pasado.json().path("mensaje").asText()).doesNotContain("437");
        assertThat(salida.getAll()).contains("AP-CU40-02").doesNotContain("437.29", "438.31");
    }

    @Test
    @DisplayName("rechaza · sin saldo que alcance, lo que tiene la persona tampoco queda en la bitacora")
    void sinRastroDelSaldo(CapturedOutput salida) {
        var pasado = mandar("9431.27");

        assertThat(pasado.codigo()).as(pasado.crudo()).isEqualTo("AP-CU12-01");
        // El saldo lo diria el mensaje del rechazo («tenes …»), no cualquier linea: el aviso de Kafka tambien dice
        // «quedan».
        var delRechazo = salida.getAll()
                .lines()
                .filter(linea -> !linea.contains("Kafka no contesta: los eventos quedan PENDIENTE"))
                .collect(java.util.stream.Collectors.joining("\n"));
        assertThat(delRechazo).contains("AP-CU12-01").doesNotContain("quedan", "9431.27");
    }
}
