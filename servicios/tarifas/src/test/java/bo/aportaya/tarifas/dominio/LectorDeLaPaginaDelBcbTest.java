package bo.aportaya.tarifas.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * D29 · el lector de la portada del BCB, en los tres niveles del contrato de la pagina. El doble es HTML GRABADO: el
 * recorte literal de la tarjeta «Tipo de cambio oficial» de {@code https://www.bcb.gob.bo/} descargada el 2026-12-09
 * ({@code resources/bcb/portada-recorte-20261209.html}); los casos limite e invalidos son variaciones de ese mismo
 * recorte. Ninguna cotizacion se escribe a mano como si fuera oficial: lo que se afirma aca es que el lector entiende
 * lo que la pagina real publico y rechaza todo lo demas.
 */
class LectorDeLaPaginaDelBcbTest {

    private static String grabado() {
        try (var in = LectorDeLaPaginaDelBcbTest.class.getResourceAsStream("/bcb/portada-recorte-20261209.html")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** El recorte grabado con una pieza cambiada: el resto de la pagina sigue siendo la real. */
    private static String con(String de, String a) {
        String html = grabado();
        assertThat(html).as("el recorte grabado contiene lo que el caso cambia").contains(de);
        return html.replace(de, a);
    }

    private static void rechaza(String html) {
        assertThatThrownBy(() -> LectorDeLaPaginaDelBcb.leer(html)).isInstanceOf(CotizacionOficialNoDisponible.class);
    }

    @Test
    @DisplayName("Correcto · la tarjeta grabada de la pagina real: 8 de diciembre de 2026, 12,10 bolivianos por dolar")
    void laPaginaGrabada() {
        var lectura = LectorDeLaPaginaDelBcb.leer(grabado());

        assertThat(lectura.fecha()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(lectura.bolivianosPorDolar()).isEqualByComparingTo("12.10");
    }

    @Test
    @DisplayName("Límite · la tarjeta rodeada del resto de la portada se lee igual (las clases extra no importan)")
    void dentroDeLaPortada() {
        String portada = "<html><body><article class=\"otra\">x</article>"
                + grabado().replace("bcb-kpi2-card is-tc-oficial", "bcb-kpi2-card extra is-tc-oficial otra-mas")
                + "<footer>12,99</footer></body></html>";

        assertThat(LectorDeLaPaginaDelBcb.leer(portada).bolivianosPorDolar()).isEqualByComparingTo("12.10");
    }

    @ParameterizedTest(name = "Límite · el valor «{0}» es un decimal simple y se lee tal cual")
    @ValueSource(strings = {"6,96", "7", "12.10", "12,123456", "1234,5"})
    void valoresAdmitidos(String valor) {
        var lectura = LectorDeLaPaginaDelBcb.leer(con(">12,10<", ">" + valor + "<"));

        assertThat(lectura.bolivianosPorDolar()).isEqualByComparingTo(new BigDecimal(valor.replace(',', '.')));
    }

    @ParameterizedTest(name = "Inválido · el valor «{0}» no es un decimal simple: falla cerrado, no se adivina")
    @ValueSource(
            strings = {"", "abc", "0", "0,00", "-3,00", "12,10 Bs", "1.234,56", "12,1234567", "12,,10", " ", "1e1"})
    void valoresRechazados(String valor) {
        rechaza(con(">12,10<", ">" + valor + "<"));
    }

    @ParameterizedTest(name = "Inválido · la fecha «{0}» no es AAAA-MM-DD")
    @ValueSource(strings = {"08/12/2026", "2026-13-01", "2026-12-8", "ayer", ""})
    void fechasRechazadas(String fecha) {
        rechaza(con("datetime=\"2026-12-08\"", "datetime=\"" + fecha + "\""));
    }

    @Test
    @DisplayName("Inválido · dos fechas (una etiqueta de rango) o ninguna: no se elige una al azar")
    void fechasAmbiguas() {
        rechaza(con(
                "<time datetime=\"2026-12-08\">MARTES 8 DE DICIEMBRE, 2026</time>",
                "<time datetime=\"2026-12-06\">SABADO</time><time datetime=\"2026-12-08\">LUNES</time>"));
        rechaza(con("<time datetime=\"2026-12-08\">MARTES 8 DE DICIEMBRE, 2026</time>", "MARTES 8 DE DICIEMBRE"));
    }

    @Test
    @DisplayName("Inválido · otro par de monedas (euros): no se lee como bolivianos por dolar")
    void otroPar() {
        rechaza(con("Bolivianos por dólar estadounidense", "Bolivianos por euro"));
    }

    @Test
    @DisplayName("Inválido · sin tarjeta, con dos tarjetas, vacia o nula: no hay cotizacion")
    void sinTarjetaOMasDeUna() {
        rechaza(con("is-tc-oficial", "is-otra-cosa"));
        rechaza(grabado() + grabado());
        rechaza("");
        rechaza("   ");
        rechaza(null);
        rechaza("<html><body>Mantenimiento</body></html>");
    }

    @Test
    @DisplayName("Inválido · sin el valor, o con el valor duplicado: no se lee")
    void valorAusenteODuplicado() {
        rechaza(con("<span class=\"bcb-tco-num\">12,10</span>", ""));
        rechaza(con(
                "<span class=\"bcb-tco-num\">12,10</span>",
                "<span class=\"bcb-tco-num\">12,10</span><span class=\"bcb-tco-num\">12,11</span>"));
    }
}
