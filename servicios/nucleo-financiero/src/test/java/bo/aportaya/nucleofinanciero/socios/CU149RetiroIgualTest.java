package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio.Solicitado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 181 · el portal pudo perder la clave: un retiro del negocio igual a otro reciente avisa y no se pide solo. */
class CU149RetiroIgualTest extends BaseDeRetiroDeSocio {

    private Solicitado pedir(String monto, String clave, boolean esOtro) {
        return retirosCU.solicitar(socio, Dinero.de(monto, Moneda.BOB), STEP_UP_VALIDO, clave, esOtro, admin);
    }

    private static String nueva() {
        return UUID.randomUUID().toString();
    }

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                cuentaDelSocio);
    }

    private String retenido() {
        return dslFixtura
                .fetchOne(
                        "SELECT saldo_retenido::text FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                        cuentaDelSocio)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "rechaza el segundo retiro igual con otra clave, y dice cual es el primero; si dice que es otro, con la misma clave sale")
    void seguidos() {
        cuentaLista();
        var primero = pedir("100.00", nueva(), false);
        String clave = nueva();

        assertThatThrownBy(() -> pedir("100.00", clave, false)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            assertThat(e.codigo().valor()).isEqualTo("AP-CU11-25");
            assertThat(e.detalle())
                    .containsEntry(
                            "ordenRetiroId", primero.salida().ordenRetiroId().toString());
        });
        assertThat(ordenes()).isEqualTo(1);
        assertThat(retenido()).isEqualTo("100.00");

        pedir("100.01", nueva(), false);
        pedir("100.00", clave, true);
        assertThat(ordenes()).isEqualTo(3);
        assertThat(retenido()).isEqualTo("300.01");
    }

    @Test
    @DisplayName("concurrencia · dos iguales a la vez con claves distintas: uno solo sale y se retiene una vez")
    void aLaVez() throws Exception {
        cuentaLista();
        var largada = new CyclicBarrier(2);
        Callable<String> pedido = () -> {
            largada.await();
            try {
                pedir("100.00", nueva(), false);
                return "SALIO";
            } catch (ErrorDeNegocio e) {
                return e.codigo().valor();
            }
        };
        var resultados = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var uno = hilos.submit(pedido);
            var dos = hilos.submit(pedido);
            resultados.add(uno.get());
            resultados.add(dos.get());
        }
        assertThat(resultados).containsExactlyInAnyOrder("SALIO", "AP-CU11-25");
        assertThat(ordenes()).isEqualTo(1);
        assertThat(retenido()).isEqualTo("100.00");
    }
}
