package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Resultado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-27 · el candado por persona, sin depender de la suerte: la primera operacion queda sin confirmar y la segunda tiene
 * que quedar esperandola. Datos sinteticos.
 */
class CU27CandadoPorPersonaTest extends BaseDePagoDeRestringido {

    private static final String ESPERANDO =
            """
            SELECT count(*)::int FROM pg_locks
             WHERE locktype = 'advisory' AND NOT granted
               AND database = (SELECT oid FROM pg_database WHERE datname = current_database())
            """;

    private <T> CompletableFuture<T> conLaPrimeraSinConfirmar(Runnable primera, Supplier<T> segunda) throws Exception {
        var escrita = new CountDownLatch(1);
        var confirmar = new CountDownLatch(1);
        var uno = CompletableFuture.runAsync(() -> transaccion.execute(t -> {
            primera.run();
            escrita.countDown();
            esperar(confirmar);
            return null;
        }));
        esperar(escrita);
        var dos = CompletableFuture.supplyAsync(segunda);
        try {
            long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (contar(ESPERANDO) == 0) {
                assertThat(dos).as("la segunda no espero a la primera").isNotDone();
                assertThat(System.nanoTime()).isLessThan(hasta);
                Thread.onSpinWait();
            }
        } finally {
            confirmar.countDown();
        }
        uno.get(20, TimeUnit.SECONDS);
        return dos;
    }

    private static void esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName(
            "Dado el último pago sin confirmar · Cuando se intenta restringir · Entonces la restricción espera, ve la deuda pagada y no se aplica")
    void restringirEsperaAlPago() throws Exception {
        Deudor d = deudor(true);
        var ultimo = vuelta(cuotas(d.usuario()).getFirst(), UUID.randomUUID(), "800.00");

        var restriccion = conLaPrimeraSinConfirmar(() -> pagar(ultimo), () -> restringir(d.expedienteId(), d.gestor()));

        assertThatThrownBy(() -> restriccion.get(20, TimeUnit.SECONDS))
                .hasCauseInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya esta pagada");
        assertThat(vigentesDe(d.usuario())).isZero();
    }

    @Test
    @DisplayName(
            "Dado una restricción sin confirmar · Cuando se restringe por otro expediente de la misma persona · Entonces la segunda espera y devuelve la que ya hay")
    void dosExpedientesEnFila() throws Exception {
        Deudor d = deudor(true);
        UUID otro = segundaDeuda(new Puesta(d.usuario(), null, d.gestor()));

        var segunda = conLaPrimeraSinConfirmar(
                () -> restringir(d.expedienteId(), d.gestor()), () -> restringir(otro, d.gestor()));

        segunda.get(20, TimeUnit.SECONDS);
        assertThat(vigentesDe(d.usuario())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el pago de una deuda sin confirmar · Cuando se acredita el de la otra · Entonces el segundo espera y la restricción se levanta una sola vez")
    void dosPagosEnFila() throws Exception {
        Puesta p = conDosDeudas();
        var cuotas = cuotas(p.usuario());
        var uno = vuelta(cuotas.get(0), UUID.randomUUID(), "800.00");
        var dos = vuelta(cuotas.get(1), UUID.randomUUID(), "250.00");

        var segundo = conLaPrimeraSinConfirmar(() -> pagar(uno), () -> pagar(dos));

        assertThat(segundo.get(20, TimeUnit.SECONDS)).isEqualTo(Resultado.ABONADO);
        assertThat(sinLevantar(p.restriccionId())).isZero();
        assertThat(levantamientos(p.restriccionId())).isEqualTo(1);
    }
}
