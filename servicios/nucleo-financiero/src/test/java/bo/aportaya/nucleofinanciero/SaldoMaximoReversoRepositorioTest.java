package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 92 · un reverso devuelve la plata aunque la persona ya este por encima de su maximo. */
class SaldoMaximoReversoRepositorioTest extends BaseDeContraAsiento {

    @Test
    @DisplayName("el reverso de un aporte acredita por encima del maximo")
    void reverso() {
        fixtura.limite("SALDO_MAXIMO", "ESTANDAR", "OPERACION", BigDecimal.ONE, null);
        var aplicado = aporteAplicado("200.00");
        assertThat(saldoDelLibro(aplicado.aporte().billetera())).isEqualByComparingTo("800.00");
        var solicitud = solicitar(aplicado.transaccion(), "sm-reverso", operador(fixtura.usuario()));
        autorizar(solicitud, fixtura.usuario());
        assertThat(saldoDelLibro(aplicado.aporte().billetera())).isEqualByComparingTo("1000.00");
    }
}
