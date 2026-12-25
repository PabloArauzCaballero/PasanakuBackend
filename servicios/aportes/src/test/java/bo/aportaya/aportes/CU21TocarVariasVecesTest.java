package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-21 · tocar varias veces «pagar» con el saldo justo: un pago, y nadie recibe «no te alcanza» por su propio pago. */
class CU21TocarVariasVecesTest extends BaseDePagoConSaldoPorHttp {

    private int pagos() {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }

    @Test
    @DisplayName(
            "reintento · otro toque igual paga mientras este pregunta el saldo: los dos ven el mismo pago, este ya debitado o no")
    void elMismoPago() {
        for (String quedaDespues : new String[] {"100.00", "0.00"}) {
            tiene("100.00", "BOB");
            UUID clave = UUID.randomUUID();
            var otro = new CompletableFuture<Http>();
            mientrasPreguntaElSaldo.set(() -> {
                otro.complete(pagar(clave));
                tiene(quedaDespues, "BOB");
            });

            var este = pagar(clave);

            assertThat(otro.join().estado()).isEqualTo(201);
            assertThat(este.estado()).as(este.json().toString()).isEqualTo(200);
            assertThat(este.json().path("pagoId")).isEqualTo(otro.join().json().path("pagoId"));
            assertThat(pagos()).isEqualTo(1);
            obligacion = fixtura.obligacion(fixtura.usuario(), "100.00", 10).id();
            persona = fixtura.usuario();
        }
    }

    @Test
    @DisplayName("rechaza · con otra clave se le dice que ya esta en proceso, no que le falta plata")
    void conOtraClave() {
        tiene("100.00", "BOB");
        mientrasPreguntaElSaldo.set(() -> pagar(UUID.randomUUID()));

        assertThat(pagar(UUID.randomUUID()).codigo()).isEqualTo("AP-CU21-18");
        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · seis toques a la vez, diez vueltas: un pago por vuelta y seis respuestas con el mismo")
    void seisToques() {
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            persona = fixtura.usuario();
            obligacion = fixtura.obligacion(persona, "100.00", 10).id();
            tiene("100.00", "BOB");
            UUID clave = UUID.randomUUID();
            var toques =
                    IntStream.range(0, 6)
                            .mapToObj(i -> CompletableFuture.supplyAsync(() -> pagar(clave)))
                            .toList()
                            .stream()
                            .map(CompletableFuture::join)
                            .toList();
            assertThat(toques)
                    .allSatisfy(
                            t -> assertThat(t.estado()).as(t.json().toString()).isIn(200, 201));
            assertThat(toques.stream()
                            .map(t -> t.json().path("pagoId").asText())
                            .distinct())
                    .hasSize(1);
            assertThat(pagos()).isEqualTo(1);
        }
    }
}
