package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** CU-12 · un QR dinamico no se da por pagado con una transaccion que no es la suya. */
@ExtendWith(OutputCaptureExtension.class)
class CU12ClaveCompartidaTest extends BaseDeNegocioPorQr {

    @Autowired
    private CU12TransferirSaldo transferencias;

    private UUID suBilletera;

    private String qrDePersona(String monto) {
        UUID quienCobra = fixtura.usuario();
        suBilletera = fixtura.billetera(quienCobra, "ESTANDAR", BigDecimal.ZERO);
        var r = enviar(
                quienCobra,
                "/billetera/qr",
                null,
                "{\"cuentaBilleteraId\":\"" + suBilletera + "\",\"modalidad\":\"DINAMICO\",\"monto\":{\"monto\":\""
                        + monto + "\",\"moneda\":\"BOB\"}}");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("contenido").asText();
    }

    private void transferir(UUID clave) {
        transferencias.ejecutar(
                new EntradaTransferencia(
                        clave.toString(),
                        billetera,
                        suBilletera,
                        EscenarioDeRetiro.bob("5.00"),
                        "Pago por QR",
                        Optional.empty(),
                        Optional.empty()),
                contextoDe(persona));
    }

    @RepeatedTest(20)
    @DisplayName("concurrencia · transferencia y pago del QR con la misma clave: el QR queda usado solo si se confirmo")
    void aLaVez() throws Exception {
        String contenido = qrDePersona("5.00");
        UUID clave = UUID.randomUUID();
        List<Callable<Http>> dos = List.of(
                () -> {
                    transferir(clave);
                    return null;
                },
                () -> pagar(persona, billetera, contenido, "5.00", clave));
        Http pago;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var salidas = hilos.invokeAll(dos);
            salidas.get(0).get();
            pago = salidas.get(1).get();
        }
        int usados = contar(
                "SELECT count(*)::int FROM nucleo_financiero.qr_transferencia WHERE cuenta_billetera_id = ? AND estado = 'USADO'",
                suBilletera);
        int gastadas = contar(
                "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?", persona);
        assertThat(gastadas)
                .as("el QR se usa si y solo si se gasto la confirmacion")
                .isEqualTo(usados);
        if (usados == 0) {
            assertThat(pago.codigo()).isEqualTo("AP-CU12-06");
        } else {
            assertThat(pago.estado()).as(pago.crudo()).isEqualTo(201);
        }
        assertThat(saldos(suBilletera)).isEqualTo("5.00/0.00");
        assertThat(saldos(billetera)).isEqualTo("995.00/0.00");
    }

    @Test
    @DisplayName(
            "rechaza · la clave de una transferencia ya hecha no paga un QR dinamico (AP-CU12-06), y sigue vigente")
    void despues() {
        String contenido = qrDePersona("5.00");
        UUID clave = UUID.randomUUID();
        transferir(clave);

        assertThat(pagar(persona, billetera, contenido, "5.00", clave).codigo()).isEqualTo("AP-CU12-06");
        assertThat(pagar(persona, billetera, contenido, "5.00", UUID.randomUUID())
                        .estado())
                .isEqualTo(201);
    }

    @Test
    @DisplayName("rechaza · escribir en el registro el importe, el QR o la evidencia de un pago (regla 90.2.1)")
    void registroSinImportes(CapturedOutput registro) {
        String contenido = qr("61.37");
        UUID clave = UUID.randomUUID();
        String evidencia = confirmacion(persona, billetera, contenido, "61.37", clave);

        assertThat(pagarCon(persona, billetera, contenido, "61.37", clave, evidencia)
                        .estado())
                .isEqualTo(201);

        assertThat(registro.getAll()).contains("CU-24 · Asiento contable registrado");
        assertThat(registro.getAll())
                .doesNotContain("61.37")
                .doesNotContain(contenido)
                .doesNotContain(evidencia);
    }
}
