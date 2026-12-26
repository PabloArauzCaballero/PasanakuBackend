package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * Condicion 181 · una salida de plata termina en su plazo o no paso. La base trabada es otra conexion con la billetera tomada. Por
 * HTTP y con el rol real; el plazo es corto para no esperar los 20 segundos; que a
 * tiempo todo siga igual lo prueba el resto de la suite, que corre con el de verdad.
 */
@TestPropertySource(properties = "aportaya.plazo-del-pedido=PT1.5S")
class CU11TopeDeDuracionTest extends BaseConRolReal {

    private UUID destino;

    @BeforeEach
    void cuenta() {
        destino = cuentaDeCobroLista();
    }

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?", billetera);
    }

    @Test
    @DisplayName(
            "concurrencia · con la billetera trabada, el retiro contesta «no sabemos todavia» en su plazo; al destrabarse no quedo nada, y repetir lo hace una vez")
    void trabada() throws Exception {
        UUID clave = UUID.randomUUID();
        String codigo = evidencia(destino, "100.00", clave);
        try (Connection otra = BaseDePrueba.conexion()) {
            otra.setAutoCommit(false);
            try (var s =
                    otra.prepareStatement("SELECT 1 FROM nucleo_financiero.cuenta_billetera WHERE id = ? FOR UPDATE")) {
                s.setObject(1, billetera);
                s.execute();
            }
            long desde = System.nanoTime();
            var r = retirar(destino, "100.00", clave, codigo);
            assertThat(r.estado()).as(r.crudo()).isEqualTo(503);
            assertThat(r.codigo()).isEqualTo("AP-CU00-04");
            assertThat(r.crudo()).doesNotContain("no se hizo", "100.00");
            assertThat(Duration.ofNanos(System.nanoTime() - desde)).isLessThan(Duration.ofSeconds(5));
            otra.rollback();
        }
        assertThat(ordenes()).isZero();
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        var otraVez = retirar(destino, "100.00", clave, codigo);
        assertThat(otraVez.estado()).as(otraVez.crudo()).isEqualTo(201);
        var repetido = retirar(destino, "100.00", clave, codigo);
        assertThat(repetido.json().path("ordenRetiroId"))
                .isEqualTo(otraVez.json().path("ordenRetiroId"));
        assertThat(ordenes()).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }
}
