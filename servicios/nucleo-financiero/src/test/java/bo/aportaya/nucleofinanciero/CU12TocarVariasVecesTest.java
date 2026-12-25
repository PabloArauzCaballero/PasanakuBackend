package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** CU-12 · el mismo pago enviado varias veces: se cobra una, y todos los envios ven el mismo comprobante. */
// El que espera tiene que llegar a cobrar, no rendirse antes de que publicidad conteste.
@TestPropertySource(properties = "aportaya.socios.publicidad.timeout=PT10S")
class CU12TocarVariasVecesTest extends BaseDeNegocioPorQr {

    @Test
    @DisplayName(
            "reintento · un envio que espera mientras otro igual paga devuelve ese pago, no «ya no esta disponible»; con otra clave, si")
    void elQueEsperaVeElMismoPago() throws InterruptedException {
        String contenido = qr("150.00");
        UUID clave = UUID.randomUUID();
        String directorio = "/publicidad/socios/" + negocio;
        otros.tarda(directorio, 1500);
        var elLento = CompletableFuture.supplyAsync(() -> pagar(persona, billetera, contenido, "150.00", clave));
        // Condicion, no tiempo: el lento ya le pregunto a publicidad, o sea que ya no encontro un pago previo.
        long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (otros.pedidos.stream().noneMatch(p -> p.equals("GET " + directorio))) {
            assertThat(System.nanoTime()).isLessThan(hasta);
            TimeUnit.MILLISECONDS.sleep(5);
        }
        otros.tarda(directorio, 0);
        var elRapido = pagar(persona, billetera, contenido, "150.00", clave);
        assertThat(elRapido.estado()).as(elRapido.crudo()).isEqualTo(201);

        var visto = elLento.join();

        assertThat(visto.estado()).as(visto.crudo()).isEqualTo(201);
        assertThat(visto.json().path("transaccionId")).isEqualTo(elRapido.json().path("transaccionId"));
        assertThat(pagosDe(persona)).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo("850.00/0.00");
        assertThat(pagar(persona, billetera, contenido, "150.00", UUID.randomUUID())
                        .codigo())
                .isEqualTo("AP-CU12-09");
    }

    @Test
    @DisplayName("concurrencia · seis toques a la vez, varias veces: un cobro y seis comprobantes iguales")
    void seisToques() {
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            String contenido = qr("10.00");
            UUID clave = UUID.randomUUID();
            String evidencia = confirmacion(persona, billetera, contenido, "10.00", clave);
            var envios = IntStream.range(0, 6)
                    .mapToObj(i -> CompletableFuture.supplyAsync(
                            () -> pagarCon(persona, billetera, contenido, "10.00", clave, evidencia)))
                    .toList()
                    .stream()
                    .map(CompletableFuture::join)
                    .toList();
            assertThat(envios)
                    .allSatisfy(e -> assertThat(e.estado()).as(e.crudo()).isEqualTo(201));
            assertThat(envios.stream().map(e -> e.json().path("transaccionId").asText()))
                    .containsOnly(envios.getFirst().json().path("transaccionId").asText());
        }
        assertThat(pagosDe(persona)).isEqualTo(10);
        assertThat(saldos(billetera)).isEqualTo("900.00/0.00");
    }
}
