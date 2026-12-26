package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-192 · lo que se movio sin asiento y los asientos que no cuadran, por HTTP y con el rol real de la base. */
class CU192ControlTest extends BaseDelLibro {

    private static List<String> campo(JsonNode items, String nombre) {
        var salida = new ArrayList<String>();
        items.forEach(i -> salida.add(i.path(nombre).asText()));
        return salida;
    }

    private JsonNode control() {
        var r = libro("control" + PERIODO);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        return r.json();
    }

    @Test
    @DisplayName(
            "Dada una recarga aplicada sin asiento · Cuando se controla el período · Entonces aparece como faltante con su importe y su moneda · Y las que tienen asiento no aparecen")
    void faltantes() {
        UUID conAsiento = UUID.randomUUID();
        movimiento(
                "RECARGA",
                "ORDEN_RECARGA",
                conAsiento,
                "50.00",
                "BOB",
                asientoCuadrado("BILLETERA", conAsiento, "50.00"));
        UUID enBob = movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "0.10", "BOB", null);
        movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "0.20", "BOB", null);
        movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "7.00", "USD", null);
        movimiento("INVERSION", "ORDEN_INVERSION", UUID.randomUUID(), "9.00", "BOB", null);

        var r = control();

        assertThat(r.path("movimientosRevisados").asLong()).isEqualTo(5);
        assertThat(r.path("asientosRevisados").asLong()).isEqualTo(1);
        assertThat(r.path("asientosQueNoCuadran").asLong()).isZero();
        var renglones = new ArrayList<String>();
        r.path("porRevisar")
                .forEach(g -> renglones.add(
                        g.path("tipo").asText() + " " + g.path("situacion").asText() + " "
                                + g.path("cantidad").asLong() + " "
                                + g.path("importe").path("monto").asText() + " "
                                + g.path("importe").path("moneda").asText()));
        // 0.10 + 0.20 = 0.30 exacto, y BOB con USD nunca se suman.
        assertThat(renglones)
                .containsExactly(
                        "INVERSION SIN_REGLA_CONTABLE 1 9.00 BOB",
                        "RECARGA SIN_ASIENTO 2 0.30 BOB",
                        "RECARGA SIN_ASIENTO 1 7.00 USD");

        var faltan = libro("control/movimientos-por-revisar" + PERIODO + "&situacion=SIN_ASIENTO")
                .json()
                .path("items");
        assertThat(faltan).hasSize(3);
        assertThat(campo(faltan, "transaccionId")).contains(enBob.toString());
        assertThat(campo(faltan, "situacion")).containsOnly("SIN_ASIENTO");
        assertThat(rastros(persona, "LECTURA")).isEqualTo(1);
        assertThat(campo(
                        libro("control/movimientos-por-revisar" + PERIODO + "&situacion=SIN_REGLA_CONTABLE")
                                .json()
                                .path("items"),
                        "tipo"))
                .containsExactly("INVERSION");
        // Las 23:30 de Bolivia ya son el dia siguiente en UTC: el dia que cuenta es el de Bolivia.
        assertThat(libro("control?desde=2026-02-11&hasta=2026-02-11")
                        .json()
                        .path("movimientosRevisados")
                        .asLong())
                .isZero();
    }

    @Test
    @DisplayName(
            "Dada una devolución del fondo a dos personas con un solo asiento · Cuando se controla el período · Entonces ninguno de los dos movimientos figura como faltante")
    void devolucionDelFondo() {
        UUID fondo = UUID.randomUUID();
        UUID otra = fixtura.billetera(fixtura.usuario(), "ESTANDAR", BigDecimal.ZERO);
        movimiento("DEVOLUCION", "AJUSTE", fondo, "30.00", "BOB", null);
        movimientoDe(otra, "DEVOLUCION", "AJUSTE", fondo, "20.00", "BOB", null);
        assertThat(control().path("porRevisar").get(0).path("cantidad").asLong())
                .isEqualTo(2);

        asientoCuadrado("AJUSTE", fondo, "50.00");

        assertThat(control().path("porRevisar")).isEmpty();

        // Un asiento cubre a los dos: si a una persona se le acredito de mas, ninguno de los dos coincide.
        movimientoDe(otra, "DEVOLUCION", "AJUSTE", fondo, "0.01", "BOB", null);
        assertThat(campo(control().path("porRevisar"), "situacion")).containsExactly("ASIENTO_NO_COINCIDE");
        assertThat(control().path("porRevisar").get(0).path("cantidad").asLong())
                .isEqualTo(3);
    }

    @Test
    @DisplayName(
            "Dado un movimiento cuyo asiento es por otro importe o en otra moneda · Cuando se controla el período · Entonces aparece como asiento que no coincide · Y el que coincide no aparece")
    void noCoincide() {
        movimiento(
                "RETIRO",
                "ORDEN_RETIRO",
                UUID.randomUUID(),
                "100.00",
                "BOB",
                asientoCuadrado("BILLETERA", UUID.randomUUID(), "100.00"));
        UUID menos = movimiento(
                "RETIRO",
                "ORDEN_RETIRO",
                UUID.randomUUID(),
                "100.00",
                "BOB",
                asientoCuadrado("BILLETERA", UUID.randomUUID(), "50.00"));
        UUID otraMoneda = movimiento(
                "RETIRO",
                "ORDEN_RETIRO",
                UUID.randomUUID(),
                "100.00",
                "USD",
                asientoCuadrado("BILLETERA", UUID.randomUUID(), "100.00"));
        UUID sinLineas = movimiento(
                "RETIRO",
                "ORDEN_RETIRO",
                UUID.randomUUID(),
                "100.00",
                "BOB",
                asiento("BILLETERA", UUID.randomUUID(), null, ""));

        var lista = libro("control/movimientos-por-revisar" + PERIODO + "&situacion=ASIENTO_NO_COINCIDE")
                .json()
                .path("items");

        assertThat(campo(lista, "transaccionId"))
                .containsExactlyInAnyOrder(menos.toString(), otraMoneda.toString(), sinLineas.toString());
        assertThat(campo(lista, "situacion")).containsOnly("ASIENTO_NO_COINCIDE");
        assertThat(lista.get(0).path("asiento").path("numero").isNumber()).isTrue();
        assertThat(campo(control().path("porRevisar"), "situacion")).containsOnly("ASIENTO_NO_COINCIDE");
        assertThat(campo(control().path("porRevisar"), "cantidad")).containsExactly("2", "1");
        assertThat(libro("operaciones/MOVIMIENTO/" + menos)
                        .json()
                        .path("situacion")
                        .asText())
                .isEqualTo("ASIENTO_NO_COINCIDE");
        assertThat(libro("control/movimientos-por-revisar" + PERIODO).json().path("items"))
                .hasSize(3);
        assertThat(libro("control/movimientos-por-revisar" + PERIODO + "&situacion=SIN_ASIENTO")
                        .json()
                        .path("items"))
                .isEmpty();
    }

    @Test
    @DisplayName(
            "Dados más movimientos sin asiento que los que entran en una página · Cuando se recorren las páginas · Entonces salen todos sin repetir ni saltear")
    void paginas() {
        var esperados = new ArrayList<String>();
        for (int i = 0; i < 5; i++) {
            esperados.add(movimiento("RETIRO", "ORDEN_RETIRO", UUID.randomUUID(), "1.00", "BOB", null)
                    .toString());
        }
        var vistos = new ArrayList<String>();
        var secuencias = new ArrayList<Long>();
        String siguiente = "";
        for (int i = 0; siguiente != null && i < 10; i++) {
            var pagina = libro("control/movimientos-por-revisar" + PERIODO + "&limite=2" + siguiente)
                    .json();
            vistos.addAll(campo(pagina.path("items"), "transaccionId"));
            pagina.path("items").forEach(m -> secuencias.add(m.path("secuencia").asLong()));
            var cursor = pagina.path("proximoAntesDeSecuencia");
            siguiente = cursor.isNumber() ? "&antesDeSecuencia=" + cursor.asLong() : null;
        }
        assertThat(vistos).containsExactlyInAnyOrderElementsOf(esperados);
        assertThat(secuencias).isSortedAccordingTo(Comparator.reverseOrder());
    }

    @Test
    @DisplayName(
            "Dados un asiento descuadrado, uno sin líneas y uno con dos monedas · Cuando se controla el período · Entonces aparecen los tres y no el que cuadra · Y el libro los lista sin fallar y sin sumar monedas distintas")
    void rotos() {
        // R-AUD-05 y R-AUD-12 impiden escribirlos: ver BaseDelLibro.
        UUID descuadrado = asiento("AJUSTE", UUID.randomUUID(), null, "", debe("10.00", "BOB"), haber("9.99", "BOB"));
        UUID sinLineas = asiento("AJUSTE", UUID.randomUUID(), null, "");
        UUID dosMonedas = asiento("AJUSTE", UUID.randomUUID(), null, "", debe("5.00", "BOB"), haber("5.00", "USD"));
        UUID sano = asientoCuadrado("AJUSTE", UUID.randomUUID(), "3.00");

        assertThat(control().path("asientosRevisados").asLong()).isEqualTo(4);
        assertThat(control().path("asientosQueNoCuadran").asLong()).isEqualTo(3);
        var lista = libro("control/asientos-que-no-cuadran" + PERIODO).json().path("items");
        assertThat(campo(lista, "asientoId"))
                .containsExactly(dosMonedas.toString(), sinLineas.toString(), descuadrado.toString());
        assertThat(campo(lista, "cuadra")).containsOnly("false");

        var todos = libro("asientos" + PERIODO).json().path("items");
        assertThat(campo(todos, "asientoId")).hasSize(4).contains(sano.toString());
        var mezclado = libro("asientos/" + dosMonedas).json();
        assertThat(mezclado.hasNonNull("totalDebe")).isFalse();
        assertThat(mezclado.hasNonNull("moneda")).isFalse();
        assertThat(mezclado.path("totales")).hasSize(2);
        assertThat(mezclado.path("totales").get(0).path("debe").asText()).isEqualTo("5.00");
        assertThat(mezclado.path("totales").get(1).path("haber").asText()).isEqualTo("5.00");
        assertThat(libro("asientos/" + sinLineas).json().path("totales")).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un asiento corregido por su contra-asiento · Cuando se filtra por situación · Entonces el original sale como reversado y el otro como reversa · Y cada uno nombra al otro")
    void situaciones() {
        UUID origen = UUID.randomUUID();
        UUID original = asientoCuadrado("AJUSTE", origen, "12.00");
        UUID contra = asiento("AJUSTE", origen, original, "", haber("12.00", "BOB"), debe("12.00", "BOB"));
        UUID vigente = asientoCuadrado("AJUSTE", UUID.randomUUID(), "12.00");

        var reversado =
                libro("asientos" + PERIODO + "&situacion=REVERSADO").json().path("items");
        var reversa = libro("asientos" + PERIODO + "&situacion=REVERSA").json().path("items");

        assertThat(campo(reversado, "asientoId")).containsExactly(original.toString());
        assertThat(campo(reversado, "reversadoPor")).containsExactly(contra.toString());
        assertThat(campo(reversado, "situacion")).containsExactly("REVERSADO");
        assertThat(campo(reversa, "asientoId")).containsExactly(contra.toString());
        assertThat(campo(reversa, "reversaDe")).containsExactly(original.toString());
        assertThat(campo(
                        libro("asientos" + PERIODO + "&situacion=VIGENTE")
                                .json()
                                .path("items"),
                        "asientoId"))
                .containsExactly(vigente.toString());
    }

    @Test
    @DisplayName(
            "Dados asientos de distinta moneda y tipo de operación · Cuando se filtra por moneda y por tipo · Entonces sale solo lo pedido")
    void filtros() {
        UUID enUsd = asiento("AJUSTE", UUID.randomUUID(), null, "", debe("4.00", "USD"), haber("4.00", "USD"));
        UUID deRecarga = asientoCuadrado("BILLETERA", UUID.randomUUID(), "50.00");
        movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "50.00", "BOB", deRecarga);
        UUID compra = movimiento("COMPRA_A_ALIADO", "COMPRA_A_ALIADO", UUID.randomUUID(), "6.00", "BOB", null);
        UUID deCompra = asientoCuadrado("BILLETERA", compra, "6.00");

        assertThat(campo(libro("asientos" + PERIODO + "&moneda=USD").json().path("items"), "asientoId"))
                .containsExactly(enUsd.toString());
        assertThat(campo(
                        libro("asientos" + PERIODO + "&tipoDeMovimiento=RECARGA")
                                .json()
                                .path("items"),
                        "asientoId"))
                .containsExactly(deRecarga.toString());
        assertThat(campo(
                        libro("asientos" + PERIODO + "&tipoDeMovimiento=COMPRA_A_ALIADO")
                                .json()
                                .path("items"),
                        "asientoId"))
                .containsExactly(deCompra.toString());
    }

    @Test
    @DisplayName("rechaza · un período al revés o de más de 366 días: AP-CU192-01 en las tres consultas del control")
    void periodoNoValido() {
        for (String ruta :
                new String[] {"control", "control/movimientos-por-revisar", "control/asientos-que-no-cuadran"}) {
            assertThat(libro(ruta + "?desde=2026-02-10&hasta=2026-02-09").codigo())
                    .isEqualTo("AP-CU192-01");
            assertThat(libro(ruta + "?desde=2025-01-01&hasta=2026-01-02").codigo())
                    .isEqualTo("AP-CU192-01");
            assertThat(libro(ruta + "?desde=2025-01-01&hasta=2026-01-01").estado())
                    .isEqualTo(200);
            assertThat(libro(ruta).estado()).isEqualTo(200);
        }
    }
}
