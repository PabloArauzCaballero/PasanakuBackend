package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 119 · el retiro del negocio tiene el mismo tope por dia que el de la persona, sobre su propia cuenta. */
class CU149TopeDelRetiroTest extends BaseDeRetiroDeSocio {

    @Test
    @DisplayName("rechaza · dos retiros del negocio que juntos pasan el tope del dia: entra el primero")
    void elSegundoNoEntra() {
        cuentaLista();
        dslFixtura.execute(
                "UPDATE catalogo.limite_operativo_billetera SET monto_maximo = 500.00 WHERE concepto = 'RETIRO' AND nivel_debida_diligencia = 'ESTANDAR' AND ventana = 'DIA' AND id = ANY(?::uuid[])",
                (Object) limitesInsertados.stream().map(UUID::toString).toArray(String[]::new));

        retirar("300.00", UUID.randomUUID().toString());

        assertThatThrownBy(() -> retirar("300.00", UUID.randomUUID().toString()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU40-02"));
        retirar("200.00", UUID.randomUUID().toString());
        assertThat(contar(
                        "SELECT COALESCE(SUM(monto), 0)::int FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ? AND estado = 'VIGENTE'",
                        cuentaDelSocio))
                .isEqualTo(500);
    }
}
