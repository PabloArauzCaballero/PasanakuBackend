package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Condicion 181 · el pedido de pagar una cuota termina en su plazo o no deja ningun pago. */
@TestPropertySource(properties = "aportaya.plazo-del-pedido=PT2S")
class CU21TopeDeDuracionTest extends BaseDePagoConSaldoPorHttp {

    private final UUID clave = UUID.randomUUID();

    private void noSeSabe(Http r) {
        assertThat(r.estado()).as(r.json().toString()).isEqualTo(503);
        assertThat(r.codigo()).isEqualTo("AP-CU00-04");
        assertThat(quedo()).startsWith("0 pagos");
    }

    private void repetirPagaUnaVez() {
        assertThat(pagar(clave).estado()).isEqualTo(201);
        assertThat(pagar(clave).estado()).isEqualTo(200);
        assertThat(quedo()).startsWith("1 pagos");
    }

    @Test
    @DisplayName(
            "compensa · la billetera contesta el saldo cuando ya vencio: «no sabemos todavia», no queda ningun pago, y repetir con la misma clave paga una vez")
    void saldoLento() {
        tiene("100.00", "BOB");
        mientrasPreguntaElSaldo.set(
                () -> LockSupport.parkNanos(Duration.ofMillis(2_500).toNanos()));

        var r = pagar(clave);

        assertThat(r.estado()).as(r.json().toString()).isGreaterThanOrEqualTo(400);
        assertThat(quedo()).startsWith("0 pagos");
        repetirPagaUnaVez();
    }

    @Test
    @DisplayName(
            "concurrencia · con la cuota trabada contesta en su plazo; al destrabarse no quedo ningun pago, y repetir con la misma clave paga una vez")
    void cuotaTrabada() throws Exception {
        tiene("100.00", "BOB");
        try (Connection otra = BaseDePrueba.conexion()) {
            otra.setAutoCommit(false);
            try (var s = otra.prepareStatement("SELECT 1 FROM aportes.obligacion_aporte WHERE id = ? FOR UPDATE")) {
                s.setObject(1, obligacion);
                s.execute();
            }
            noSeSabe(pagar(clave));
            otra.rollback();
        }
        assertThat(quedo()).startsWith("0 pagos");
        repetirPagaUnaVez();
    }
}
