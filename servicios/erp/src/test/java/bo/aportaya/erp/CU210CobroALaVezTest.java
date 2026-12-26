package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;

/** CU-210 · anular un cobro mientras otra persona toca la misma cuenta: el candado es de la cuenta (ADR-093). */
class CU210CobroALaVezTest extends EscenarioDeAnulacion {

    private UUID cuentaDeCien() {
        return transaccion.execute(t -> cobroCU.abrir(
                new EntradaCuenta("OTRO", UUID.randomUUID(), null, new BigDecimal("100.00"), "BOB", enPeriodo(2)),
                cargador));
    }

    private UUID cobrar(UUID cuenta) {
        return transaccion
                .execute(t -> cobroCU.cobrar(
                        new EntradaCobro(cuenta, new BigDecimal("100.00"), "QR", UUID.randomUUID()), tesoreria))
                .cobroId();
    }

    private static boolean[] aLaVez(Runnable una, Runnable otra) {
        var barrera = new CyclicBarrier(2);
        var a = CompletableFuture.supplyAsync(() -> entra(barrera, una));
        var b = CompletableFuture.supplyAsync(() -> entra(barrera, otra));
        return new boolean[] {a.join(), b.join()};
    }

    private static boolean entra(CyclicBarrier barrera, Runnable accion) {
        try {
            barrera.await();
            accion.run();
            return true;
        } catch (ErrorDeNegocio e) {
            return false;
        } catch (InterruptedException | java.util.concurrent.BrokenBarrierException e) {
            throw new IllegalStateException(e);
        }
    }

    private BigDecimal cobradoVigente(UUID cuenta) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT coalesce(sum(monto), 0) FROM erp.cobro_cuenta_por_cobrar
                         WHERE cuenta_por_cobrar_id = ? AND NOT erp.fn_ctb_anulado('COBRO', id)
                        """,
                        cuenta)
                .get(0, BigDecimal.class);
    }

    @RepeatedTest(10)
    @DisplayName("concurrencia: confirmar la anulacion de un cobro y cobrar de nuevo a la vez nunca cobra de mas")
    void cobrarMientrasSeAnula() {
        UUID cuenta = cuentaDeCien();
        UUID cobro = cobrar(cuenta);
        pedir(Tipo.COBRO, cobro, pide);

        boolean[] entraron =
                aLaVez(() -> resolver(Tipo.COBRO, cobro, Resultado.CONFIRMADA, confirma), () -> cobrar(cuenta));

        assertThat(entraron[0]).isTrue();
        assertThat(cobradoVigente(cuenta)).isEqualByComparingTo(entraron[1] ? "100.00" : "0.00");
        assertThat(anulados(cobro)).isEqualTo(1);
    }

    @RepeatedTest(10)
    @DisplayName("concurrencia: anular la cuenta y cobrarla a la vez, entra una sola de las dos")
    void anularLaCuentaMientrasSeCobra() {
        UUID cuenta = cuentaDeCien();
        boolean[] entraron = aLaVez(() -> pedir(Tipo.CUENTA_POR_COBRAR, cuenta, pide), () -> cobrar(cuenta));
        assertThat(entraron[0]).isNotEqualTo(entraron[1]);
    }

    @RepeatedTest(10)
    @DisplayName("concurrencia: pedir anular la cuenta mientras se confirma la de su cobro nunca deja un cobro vivo")
    void anularLasDos() {
        UUID cuenta = cuentaDeCien();
        UUID cobro = cobrar(cuenta);
        pedir(Tipo.COBRO, cobro, pide);
        boolean[] entraron = aLaVez(
                () -> resolver(Tipo.COBRO, cobro, Resultado.CONFIRMADA, confirma),
                () -> pedir(Tipo.CUENTA_POR_COBRAR, cuenta, pide));
        assertThat(entraron[0]).isTrue();
        assertThat(cobradoVigente(cuenta)).isZero();
    }
}
