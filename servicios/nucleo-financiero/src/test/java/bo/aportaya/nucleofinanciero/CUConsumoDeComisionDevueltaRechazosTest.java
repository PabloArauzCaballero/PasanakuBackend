package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ComisionDevueltaEvento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeComisionDevuelta.Resultado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regla 91.6.4 · contra-asiento de la comision devuelta: concurrencia, rechazos sin marca y eventos anteriores al campo
 * {@code moneda} (ver {@link BaseDeComisionDevuelta}).
 */
class CUConsumoDeComisionDevueltaRechazosTest extends BaseDeComisionDevuelta {

    @Test
    @DisplayName(
            "limite (concurrencia): devengo 0.10 (impuesto 0.01) devuelto en dos mitades de 0.05 EN PARALELO queda en cero:"
                    + " sin serializar, las dos calculan 0.00 de impuesto y quedaria un centavo sin devolver")
    void dosDevolucionesEnParalelo() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            UUID devengo = devengoAsentado("0.10", "0.01");
            var largada = new CountDownLatch(1);
            var a = CompletableFuture.supplyAsync(() -> {
                esperar(largada);
                return devolver(devuelta(devengo, "0.05", false));
            });
            var b = CompletableFuture.supplyAsync(() -> {
                esperar(largada);
                return devolver(devuelta(devengo, "0.05", true));
            });
            largada.countDown();

            assertThat(a.get(20, TimeUnit.SECONDS).resultado()).isEqualTo(Resultado.REGISTRADO);
            assertThat(b.get(20, TimeUnit.SECONDS).resultado()).isEqualTo(Resultado.REGISTRADO);
            for (String c : List.of(cxc, ingreso, impuesto)) {
                assertThat(saldo(devengo, c)).as(c + " vuelta " + vuelta).isEqualByComparingTo("0.00");
            }
        }
    }

    private static void esperar(CountDownLatch l) {
        try {
            l.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------- invalido

    @Test
    @DisplayName(
            "invalido: el devengo todavia no esta en el mayor -> AP-CU24-06, sin asiento y SIN marca (se reintenta)")
    void sinDevengo() {
        var e = devuelta(UUID.randomUUID(), "5.00", false);

        assertThatThrownBy(() -> devolver(e)).isInstanceOf(ErrorDeNegocio.class).satisfies(x -> assertThat(codigo(x))
                .isEqualTo("AP-CU24-06"));
        assertThat(asientos(e.devengoId())).isZero();
        assertThat(marcas(e.eventoId())).isZero();
    }

    @Test
    @DisplayName("invalido: devolver mas de lo que queda (12.00 de 11.30, o algo tras la reversa total) -> AP-CU24-05")
    void excede() {
        UUID devengo = devengoAsentado("11.30", "1.30");
        var demas = devuelta(devengo, "12.00", false);
        assertThatThrownBy(() -> devolver(demas))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-05"));
        assertThat(marcas(demas.eventoId())).isZero();

        devolver(devuelta(devengo, "11.30", true));
        var trasLaReversa = devuelta(devengo, "0.01", false);
        assertThatThrownBy(() -> devolver(trasLaReversa))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-05"));
        assertThat(asientos(devengo)).isEqualTo(2);
        assertThat(marcas(trasLaReversa.eventoId())).isZero();
    }

    @Test
    @DisplayName("invalido: moneda distinta de la del devengo, monto cero, negativo o con tres decimales -> AP-CU24-07")
    void ilegibles() {
        UUID devengo = devengoAsentado("11.30", "1.30");
        var otraMoneda = new ComisionDevueltaEvento(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                devengo,
                new BigDecimal("1.00"),
                Optional.of(Moneda.USD),
                false);
        for (var e : List.of(
                otraMoneda,
                devuelta(devengo, "0.00", false),
                devuelta(devengo, "-1.00", false),
                devuelta(devengo, "1.005", false))) {
            assertThatThrownBy(() -> devolver(e))
                    .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-07"));
            assertThat(marcas(e.eventoId())).isZero();
        }
        assertThat(asientos(devengo)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: un evento anterior al campo moneda usa la del devengo")
    void sinMonedaEnElEvento() {
        UUID devengo = devengoAsentado("11.30", "1.30");
        var viejo = new ComisionDevueltaEvento(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                devengo,
                new BigDecimal("1.00"),
                Optional.empty(),
                false);

        var r = devolver(viejo);

        assertThat(r.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(lineas(r.asientoId().orElseThrow()))
                .allSatisfy(l -> assertThat(l.get(3)).isEqualTo("BOB"));
    }
}
