package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;

/** CU-210 · Dos personas sobre el mismo documento a la vez: el candado es uno por documento (ADR-093). */
class CU210ConcurrenciaTest extends EscenarioDeAnulacion {

    @RepeatedTest(5)
    @DisplayName("concurrencia: dos personas confirman a la vez, queda una sola y un solo hecho para el libro")
    void dosConfirmaciones() throws Exception {
        var factura = aprobada(factura("100.00", enPeriodo(1)));
        pagar(pago(factura.facturaId(), "100.00"));
        UUID pago = pagoDe(factura.facturaId());
        pedir(Tipo.PAGO, pago, pide);
        var otra = contextoDe(fixtura.usuario());

        int entraron = aLaVez(
                () -> resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, confirma),
                () -> resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, otra));

        assertThat(entraron).isEqualTo(1);
        assertThat(anulados(pago)).isEqualTo(1);
    }

    @RepeatedTest(5)
    @DisplayName("concurrencia: pagar y pedir la anulacion de la factura a la vez, entra una sola de las dos")
    void pagarYAnularALaVez() throws Exception {
        var factura = aprobada(factura("100.00", enPeriodo(1)));

        int entraron = aLaVez(
                () -> pagar(pago(factura.facturaId(), "100.00")), () -> pedir(Tipo.FACTURA, factura.facturaId(), pide));

        assertThat(entraron).isEqualTo(1);
    }

    private static int aLaVez(Runnable una, Runnable otra) {
        var barrera = new CyclicBarrier(2);
        return List.of(una, otra).stream()
                .map(accion -> CompletableFuture.supplyAsync(() -> {
                    try {
                        barrera.await();
                        accion.run();
                        return 1;
                    } catch (ErrorDeNegocio e) {
                        return 0;
                    } catch (InterruptedException | java.util.concurrent.BrokenBarrierException e) {
                        throw new IllegalStateException(e);
                    }
                }))
                .toList()
                .stream()
                .mapToInt(CompletableFuture::join)
                .sum();
    }
}
