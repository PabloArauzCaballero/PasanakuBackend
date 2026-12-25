package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Varias cuotas a la vez con plata para una sola: ninguna dice «pagada» sin que {@code nucleo-financiero} haya debitado. */
class CU21PagosSimultaneosTest extends BaseDePagoConSaldoPorHttp {

    @ParameterizedTest(name = "{0} cuotas")
    @ValueSource(ints = {2, 8})
    @DisplayName(
            "concurrencia: varias cuotas a la vez con plata para una sola terminan con una pagada, y ninguna dijo «pagada» antes")
    void aLaVezConPlataParaUna(int cuantas) throws Exception {
        tiene("100.00", "BOB");
        List<UUID> cuotas = IntStream.range(0, cuantas)
                .mapToObj(i -> fixtura.obligacion(persona, "100.00", 10).id())
                .toList();
        var largada = new CountDownLatch(1);
        var respuestas = new ArrayList<Http>();
        try (var hilos = Executors.newFixedThreadPool(cuantas)) {
            var enVuelo = cuotas.stream()
                    .map(c -> hilos.submit(() -> {
                        largada.await();
                        return pagar(c, UUID.randomUUID());
                    }))
                    .toList();
            largada.countDown();
            for (var f : enVuelo) {
                respuestas.add(f.get());
            }
        }

        assertThat(respuestas)
                .allSatisfy(r -> assertThat(r.json().path("estadoPago").asText("NINGUNO"))
                        .as("nadie lee «pagada» antes del debito: " + r.json())
                        .isIn("EN_PROCESO", "NINGUNO"));
        var enProceso = respuestas.stream().filter(r -> r.estado() == 201).toList();
        assertThat(enProceso).isNotEmpty();

        // nucleo atiende de a uno: debita el primero y no le alcanza para los demas.
        boolean primero = true;
        for (var r : enProceso) {
            UUID pago = pagoDe(r);
            UUID cuota = UUID.fromString(r.json().path("obligacionId").asText());
            if (primero) {
                debitado(pago, cuota);
            } else {
                noDebitado(pago, cuota);
            }
            primero = false;
        }
        assertThat(cuotas.stream().map(this::estadoDe).filter("PAGADO"::equals)).hasSize(1);
        assertThat(cuotas.stream().map(this::estadoDe).filter("PENDIENTE"::equals))
                .hasSize(cuantas - 1);
        System.out.println("A-LA-VEZ | cuotas=" + cuantas + " | EN_PROCESO=" + enProceso.size() + " | rechazadas="
                + (cuantas - enProceso.size()) + " | PAGADO al final=1");
    }

    @Test
    @DisplayName("concurrencia: la misma cuota con ocho claves a la vez deja un solo pago y un solo pedido de débito")
    void laMismaCuotaOchoVeces() throws Exception {
        tiene("1000.00", "BOB");
        try (var hilos = Executors.newFixedThreadPool(8)) {
            var enVuelo = IntStream.range(0, 8)
                    .mapToObj(i -> hilos.submit(() -> pagar(UUID.randomUUID())))
                    .toList();
            for (var f : enVuelo) {
                var r = f.get();
                assertThat(r.estado() == 201 || "AP-CU21-18".equals(r.codigo()))
                        .as(r.json().toString())
                        .isTrue();
            }
        }
        assertThat(quedo()).isEqualTo("1 pagos, PENDIENTE");
        assertThat(eventos("aportes.aporte_cobrado", obligacion)).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: quien consulta mientras se confirma nunca lee «pendiente y sin pago en proceso»")
    void laLecturaNoMiente() throws Exception {
        tiene("1000.00", "BOB");
        var vistas = new java.util.concurrent.ConcurrentHashMap<String, Integer>();
        try (var hilos = Executors.newFixedThreadPool(3)) {
            for (int i = 0; i < 8; i++) {
                UUID cuota = fixtura.obligacion(persona, "100.00", 10).id();
                UUID pago = pagoDe(pagar(cuota, UUID.randomUUID()));
                var terminado = new java.util.concurrent.atomic.AtomicBoolean();
                java.util.concurrent.Callable<Void> lector = () -> {
                    while (!terminado.get()) {
                        vistas.merge(comoLaVeLaApp(cuota), 1, Integer::sum);
                    }
                    return null;
                };
                var a = hilos.submit(lector);
                var b = hilos.submit(lector);
                Thread.onSpinWait();
                debitado(pago, cuota);
                terminado.set(true);
                a.get();
                b.get();
                vistas.merge(comoLaVeLaApp(cuota), 1, Integer::sum);
            }
        }
        System.out.println("LECTURAS | " + vistas);
        assertThat(vistas.keySet()).isSubsetOf("PENDIENTE en proceso", "PAGADO").contains("PAGADO");
    }

    private String comoLaVeLaApp(UUID cuota) throws Exception {
        var r = JSON.readTree(mvc.perform(get("/aportes/obligaciones/{id}", cuota)
                        .with(Sesiones.de(persona, "PARTICIPANTE", "BILLETERA_VER")))
                .andReturn()
                .getResponse()
                .getContentAsString());
        return r.path("estado").asText() + (r.path("pagoEnProceso").asBoolean() ? " en proceso" : "");
    }
}
