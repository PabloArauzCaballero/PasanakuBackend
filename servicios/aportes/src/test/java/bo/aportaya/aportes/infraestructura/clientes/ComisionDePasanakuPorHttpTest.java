package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ComisionDePasanaku;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 · el adaptador REAL {@link ComisionDePasanakuPorHttp} contra un servidor HTTP local (JDK) que habla el cuerpo del
 * pacto {@code contratos/pactos/aportes-tarifas-cotizar-comision.json} (la mitad productora es
 * {@code CotizarComisionPactoWebTest} de tarifas). Tres niveles (regla 65): correcto, limite e invalido. Lo que importa: lo
 * que SALE es exactamente lo que el pacto dice (la cuota como base, sin descuento ni segmento, con la clave de
 * idempotencia) y todo lo que no sea una cotizacion completa y coherente es {@code Optional.empty()} (la orden no se
 * emite, AP-CU21-12). El servidor es un doble declarado; no es `tarifas`.
 */
class ComisionDePasanakuPorHttpTest extends BaseDeComisionPorHttp {

    @Test
    @DisplayName("CORRECTO (pacto) · manda EXACTAMENTE la peticion del pacto y lee la respuesta del pacto")
    void correctoContraElPacto() throws IOException {
        JsonNode i = interaccion(pacto(), "con-comision");
        try (var tarifas =
                new TarifasDeEnsayo().responde(201, i.at("/respuesta/ejemplo").toString())) {
            var cotizacion = contra(tarifas).cotizar(pedido("500.00", Moneda.BOB));

            assertThat(cotizacion).isPresent();
            assertThat(cotizacion.get().cotizacionId().toString())
                    .isEqualTo(i.at("/respuesta/ejemplo/cotizacionId").asText());
            assertThat(cotizacion.get().comision()).isEqualTo(Dinero.de("12.50", Moneda.BOB));
            assertThat(cotizacion.get().impuesto()).isEqualTo(Dinero.de("1.63", Moneda.BOB));
            assertThat(cotizacion.get().total()).isEqualTo(Dinero.de("14.13", Moneda.BOB));
            assertThat(cotizacion.get().validaHasta().toInstant().toString()).isEqualTo("2026-12-10T12:15:00Z");

            // Lo que salio: la peticion del pacto, con la cuota como base y SIN descuento ni segmento (D21).
            assertThat(tarifas.rutas).containsExactly("POST /comisiones/cotizaciones");
            assertThat(tarifas.claves)
                    .containsExactly(UUID.nameUUIDFromBytes("orden-comision:k-1".getBytes(StandardCharsets.UTF_8))
                            .toString());
            JsonNode enviado = JSON.readTree(tarifas.cuerpos.get(0));
            assertThat(enviado).isEqualTo(i.at("/peticion/cuerpo"));
            // tarifas resume los bytes: el orden no puede depender del arranque, o el reintento recibe 409.
            assertThat(tarifas.cuerpos.get(0)).contains("\"montoBase\":{\"monto\":\"500.00\",\"moneda\":\"BOB\"}");
            assertThat(enviado.has("descuento")).isFalse();
            assertThat(enviado.has("segmentoCodigo")).isFalse();
        }
    }

    @Test
    @DisplayName("CORRECTO (pacto) · un tarifario gratuito responde en cero y es una cotizacion valida (comision cero)")
    void gratuito() throws IOException {
        JsonNode i = interaccion(pacto(), "gratuito");
        try (var tarifas =
                new TarifasDeEnsayo().responde(201, i.at("/respuesta/ejemplo").toString())) {
            var cotizacion = contra(tarifas).cotizar(pedido("500.00", Moneda.BOB));

            assertThat(cotizacion).isPresent();
            assertThat(cotizacion.get().total().esCero()).isTrue();
        }
    }

    // ---------------------------------------------------------------- limite

    @Test
    @DisplayName(
            "LIMITE · campos que tarifas agregue despues (desglose, esNueva, otros) no rompen; un 200 de reintento tambien sirve")
    void ignoraCamposDeMasYAceptaElReintento() {
        String cuerpo =
                """
                {"cotizacionId":"c8300000-0000-4000-8000-0000000000c1","campoNuevo":{"x":1},
                 "montoComision":{"monto":"0.01","moneda":"BOB","extra":"si"},
                 "montoImpuesto":{"monto":"0.00","moneda":"BOB"},"montoTotal":{"monto":"0.01","moneda":"BOB"},
                 "validaHasta":"2026-12-10T08:15:00-04:00","esNueva":false}""";
        try (var tarifas = new TarifasDeEnsayo().responde(200, cuerpo)) {
            var cotizacion = contra(tarifas).cotizar(pedido("0.10", Moneda.BOB));

            assertThat(cotizacion).isPresent();
            assertThat(cotizacion.get().total()).isEqualTo(Dinero.de("0.01", Moneda.BOB));
            // El offset se respeta: 08:15-04:00 es 12:15Z.
            assertThat(cotizacion.get().validaHasta().toInstant().toString()).isEqualTo("2026-12-10T12:15:00Z");
        }
    }

    @Test
    @DisplayName("LIMITE · un 4xx de tarifas (sin concepto 422, sin permiso 403, 404) es vacio y NO abre el circuito")
    void unCuatroXxEsUnaRespuestaDelNegocio() throws IOException {
        for (String id : List.of("sin-concepto", "sin-permiso")) {
            int estado = interaccion(pacto(), id).at("/respuesta/estado").asInt();
            try (var tarifas = new TarifasDeEnsayo().responde(estado, "{\"codigo\":\"AP-CU30-01\"}")) {
                var adaptador = contra(tarifas);
                assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB)))
                        .as(id)
                        .isEmpty();
                assertThat(adaptador.estadoDelCircuito())
                        .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED);
            }
        }
        try (var tarifas = new TarifasDeEnsayo().responde(404, "{}")) {
            assertThat(contra(tarifas).cotizar(pedido("500.00", Moneda.BOB))).isEmpty();
        }
    }

    @Test
    @DisplayName("LIMITE · un 409 no es un no: tarifas esta cotizando el mismo pedido, y se avisa para volver a mirar")
    void otroPedidoEnProceso() {
        try (var tarifas = new TarifasDeEnsayo().responde(409, "{\"codigo\":\"AP-CU00-02\"}")) {
            var adaptador = contra(tarifas);
            assertThatThrownBy(() -> adaptador.cotizar(pedido("500.00", Moneda.BOB)))
                    .isInstanceOf(ComisionDePasanaku.CotizacionEnProceso.class);
            assertThat(adaptador.estadoDelCircuito())
                    .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED);
        }
    }

    // ---------------------------------------------------------------- invalido

    @Test
    @DisplayName("INVALIDO · un 5xx de tarifas es vacio (no lanza): la orden no se emite")
    void unCincoXx() {
        for (int estado : new int[] {500, 502, 503, 504}) {
            try (var tarifas = new TarifasDeEnsayo().responde(estado, "{}")) {
                var adaptador = contra(tarifas);
                assertThatCode(() -> assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB)))
                                .as("estado %s", estado)
                                .isEmpty())
                        .doesNotThrowAnyException();
            }
        }
    }
}
