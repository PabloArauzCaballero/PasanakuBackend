package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-21 · pagar una cuota con un saldo que no alcanza. El servicio entero, por HTTP, con el rol real de la base ({@code
 * svc_aportes}). {@code nucleo-financiero} es un servidor HTTP local que responde con la forma de su contrato y {@code grupos}
 * un doble: los dos, declarados (regla 65).
 */
class CU21SaldoInsuficienteTest extends BaseDePagoConSaldoPorHttp {

    @ParameterizedTest(name = "saldo {0}")
    @ValueSource(strings = {"99.99", "0.00"})
    @DisplayName("rechaza una cuota de Bs 100 si el saldo no alcanza (AP-CU21-03): sin pago y con la cuota pendiente")
    void noAlcanza(String saldo) {
        tiene(saldo, "BOB");
        UUID clave = UUID.randomUUID();

        assertThat(pagar(clave).codigo()).isEqualTo("AP-CU21-03");
        assertThat(quedo()).isEqualTo("0 pagos, PENDIENTE");

        tiene("100.00", "BOB");
        assertThat(pagar(clave).estado()).as("con saldo, la misma clave paga").isEqualTo(201);
        assertThat(quedo()).as("falta el debito: todavia no esta pagada").isEqualTo("1 pagos, PENDIENTE");
    }

    @Test
    @DisplayName("rechaza si no se puede saber el saldo, o es de otra moneda (AP-CU21-15): no se cobra")
    void noSeSabe() {
        assertThat(pagar(UUID.randomUUID()).codigo()).as("nucleo caido").isEqualTo("AP-CU21-15");
        tiene("500.00", "USD");
        assertThat(pagar(UUID.randomUUID()).codigo()).as("otra moneda").isEqualTo("AP-CU21-15");
        tiene("500.00", "BOB");
        respuestas.put(
                "/billetera/" + BILLETERA + "/saldo",
                respuestas
                        .get("/billetera/" + BILLETERA + "/saldo")
                        .replace(BILLETERA.toString(), UUID.randomUUID().toString()));
        assertThat(pagar(UUID.randomUUID()).codigo()).as("otra cuenta").isEqualTo("AP-CU21-15");
        assertThat(quedo()).isEqualTo("0 pagos, PENDIENTE");
    }

    @Test
    @DisplayName("reintento de un pago hecho: devuelve el mismo aunque ya no haya saldo, sin volver a preguntarlo")
    void elReintentoNoPregunta() {
        tiene("100.00", "BOB");
        UUID clave = UUID.randomUUID();
        var primero = pagar(clave);
        assertThat(primero.estado()).as(primero.json().toString()).isEqualTo(201);
        tiene("0.00", "BOB");
        pedidos.clear();

        var segundo = pagar(clave);

        assertThat(segundo.estado()).isEqualTo(200);
        assertThat(segundo.json().path("pagoId")).isEqualTo(primero.json().path("pagoId"));
        assertThat(pedidos).isEmpty();
    }
}
