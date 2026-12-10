package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import bo.aportaya.plataforma.dominio.Moneda;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H3.S8.M3 · el adaptador hacia tarifas ante lo inservible: cuerpos incoherentes, lento, apagado y circuito (segunda parte). */
class ComisionDePasanakuPorHttpInvalidosTest extends BaseDeComisionPorHttp {

    @Test
    @DisplayName(
            "INVALIDO · un cuerpo que no es una cotizacion coherente es vacio: roto, incompleto, total que no cuadra, negativo, moneda ajena o decimal mal formado")
    void cuerposIncoherentes() {
        String ok = "{\"monto\":\"%s\",\"moneda\":\"%s\"}";
        String id = "\"cotizacionId\":\"c8300000-0000-4000-8000-0000000000c2\"";
        String hasta = "\"validaHasta\":\"2026-12-10T12:15:00Z\"";
        List<String> malos = List.of(
                "esto no es json",
                "",
                "null",
                "[]",
                "{}",
                // sin total
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + "," + hasta + "}",
                // sin id
                "{\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "," + hasta
                        + "}",
                // sin vigencia
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "}",
                // el total no es comision + impuesto
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.13", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "," + hasta
                        + "}",
                // negativo
                "{" + id + ",\"montoComision\":" + ok.formatted("-1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("-1.00", "BOB") + "," + hasta
                        + "}",
                // otra moneda que la de la cuota
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "USD") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "USD") + ",\"montoTotal\":" + ok.formatted("1.00", "USD") + "," + hasta
                        + "}",
                // monedas mezcladas entre las lineas
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "USD") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "," + hasta
                        + "}",
                // decimal mal formado y moneda desconocida
                "{" + id + ",\"montoComision\":" + ok.formatted("uno", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "," + hasta
                        + "}",
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "EUR") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "EUR") + ",\"montoTotal\":" + ok.formatted("1.00", "EUR") + "," + hasta
                        + "}",
                // vigencia ilegible
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB")
                        + ",\"validaHasta\":\"manana\"}");
        for (String cuerpo : malos) {
            try (var tarifas = new TarifasDeEnsayo().responde(201, cuerpo)) {
                var adaptador = contra(tarifas);
                assertThatCode(() -> assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB)))
                                .as("cuerpo %s", cuerpo)
                                .isEmpty())
                        .doesNotThrowAnyException();
            }
        }
    }

    @Test
    @DisplayName("INVALIDO · un tarifas lento: el tiempo maximo corta y el resultado es vacio")
    void tarifasLento() {
        try (var tarifas = new TarifasDeEnsayo().responde(201, "{}")) {
            tarifas.demoraMs = 1500;
            long antes = System.nanoTime();

            assertThat(contra(tarifas).cotizar(pedido("500.00", Moneda.BOB))).isEmpty();

            assertThat((System.nanoTime() - antes) / 1_000_000).isLessThan(1200);
        }
    }

    @Test
    @DisplayName("INVALIDO · tarifas apagado: nadie escucha y el resultado es vacio")
    void tarifasApagado() {
        try (var tarifas = new TarifasDeEnsayo().responde(201, "{}")) {
            var adaptador = contra(tarifas);
            tarifas.caer();

            assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB))).isEmpty();
        }
    }

    @Test
    @DisplayName("INVALIDO · tras una ventana de 5xx el circuito se abre y responde vacio SIN llamar")
    void circuitoAbierto() {
        try (var tarifas = new TarifasDeEnsayo().responde(503, "{}")) {
            var adaptador = contra(tarifas);
            for (int i = 0; i < 10; i++) {
                assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB))).isEmpty();
            }
            assertThat(adaptador.estadoDelCircuito())
                    .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN);
            int antes = tarifas.peticiones.get();

            assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB))).isEmpty();
            assertThat(tarifas.peticiones.get()).isEqualTo(antes);
        }
    }
}
