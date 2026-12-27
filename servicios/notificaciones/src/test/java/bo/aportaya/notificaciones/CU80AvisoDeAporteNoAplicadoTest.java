package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteAplicado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteCobrado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.Resultado;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El cobro y su «no aplicado» viajan por temas distintos, sin orden entre si. Llegue primero el que llegue, un aporte que el mayor
 * no aplico no deja un aviso «acreditado» preparado para siempre.
 */
class CU80AvisoDeAporteNoAplicadoTest extends BaseDeAvisosDelCiclo {

    @Test
    @DisplayName(
            "fuera de orden: Dado el no aplicado ANTES que el cobrado · Cuando llega el cobrado · Entonces no se prepara ningun aviso, tampoco si cualquiera de los dos se repite")
    void elNoAplicadoAntesQueElCobrado() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();
        UUID cobrado = UUID.randomUUID();
        UUID rechazo = UUID.randomUUID();

        assertThat(noAplicar(rechazo, pago)).isEqualTo(Resultado.CANCELADO);
        assertThat(cobrar(cobrado, pago, usuario, "500.00")).isEqualTo(Resultado.CANCELADO);
        assertThat(noAplicar(rechazo, pago)).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(cobrar(cobrado, pago, usuario, "500.00")).isEqualTo(Resultado.YA_PROCESADO);

        assertThat(preparados(pago)).isZero();
        assertThat(enCola(pago)).isZero();
    }

    @Test
    @DisplayName("fuera de orden: el no aplicado de un pago no toca el aviso de otro")
    void cadaPagoLoSuyo() {
        UUID usuario = fixtura.usuario();
        UUID bueno = UUID.randomUUID();
        noAplicar(UUID.randomUUID(), UUID.randomUUID());

        assertThat(cobrar(UUID.randomUUID(), bueno, usuario, "500.00")).isEqualTo(Resultado.PREPARADO);
        aplicar(UUID.randomUUID(), bueno);

        assertThat(enCola(bueno)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: Dado el no aplicado sin confirmar · Cuando el cobrado se procesa a la vez · Entonces lo espera y no prepara nada")
    void aLaVezPrimeroElNoAplicado() throws Exception {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        Resultado segundo = cruzar(() -> noAplicarAca(pago), () -> cobrar(UUID.randomUUID(), pago, usuario, "500.00"));

        assertThat(segundo).isEqualTo(Resultado.CANCELADO);
        assertThat(preparados(pago)).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: Dado el cobrado sin confirmar · Cuando el no aplicado se procesa a la vez · Entonces lo espera y cancela lo preparado")
    void aLaVezPrimeroElCobrado() throws Exception {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        cruzar(
                () -> avisosDelCiclo.alCobrarAporte(
                        new AporteCobrado(
                                UUID.randomUUID(),
                                pago,
                                usuario,
                                new BigDecimal("500.00"),
                                "BOB",
                                "APORTE_PERIODICO",
                                ROTULO),
                        sistema()),
                () -> noAplicar(UUID.randomUUID(), pago));

        assertThat(preparados(pago)).isZero();
    }

    /**
     * {@code primero} hace lo suyo y no confirma hasta que {@code segundo} termino o quedo esperando un candado. Sin tiempos
     * fijos: el cruce es siempre el mismo.
     */
    private Resultado cruzar(Supplier<Resultado> primero, Supplier<Resultado> segundo) throws Exception {
        var hecho = new CountDownLatch(1);
        var confirmar = new CountDownLatch(1);
        var uno = CompletableFuture.supplyAsync(() -> comoServicio(() -> {
            Resultado r = primero.get();
            hecho.countDown();
            esperar(confirmar);
            return r;
        }));
        esperar(hecho);
        var dos = CompletableFuture.supplyAsync(segundo);
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!dos.isDone() && !alguienEsperaUnCandado()) {
            assertThat(System.nanoTime()).as("el segundo ni termino ni espero").isLessThan(limite);
            Thread.onSpinWait();
        }
        confirmar.countDown();
        uno.get(30, TimeUnit.SECONDS);
        return dos.get(30, TimeUnit.SECONDS);
    }

    private boolean alguienEsperaUnCandado() {
        return contar("SELECT count(*)::int FROM pg_locks WHERE locktype = 'advisory' AND NOT granted") > 0;
    }

    private static void esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static Resultado noAplicarAca(UUID pago) {
        return avisosDelCiclo.alNoAplicarAporte(new AporteAplicado(UUID.randomUUID(), pago), sistema());
    }

    private static Resultado noAplicar(UUID evento, UUID pago) {
        return comoServicio(() -> avisosDelCiclo.alNoAplicarAporte(new AporteAplicado(evento, pago), sistema()));
    }

    private int preparados(UUID pago) {
        return contar(
                "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ? AND estado = 'CREADA'",
                "APORTE_ACREDITADO:" + pago + ":%");
    }
}
