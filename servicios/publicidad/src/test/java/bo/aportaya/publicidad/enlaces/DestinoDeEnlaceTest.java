package bo.aportaya.publicidad.enlaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeEnlaces;
import bo.aportaya.publicidad.enlaces.dominio.CodigoDeEnlace;
import bo.aportaya.publicidad.enlaces.dominio.DestinoDeEnlace;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-185 · que destinos se admiten. Los rechazos salen de la guia de redirecciones de OWASP (WSTG). */
class DestinoDeEnlaceTest {

    private static final String BASE = "https://ir.aportaya.example";

    private final ConfiguracionDeEnlaces configuracion =
            new ConfiguracionDeEnlaces(BASE + "/", List.of("aportaya.example", " "));

    @ParameterizedTest
    @CsvSource({
        "https://aportaya.example,https://aportaya.example",
        "HTTPS://AportaYa.example:443/Promo?a=1&b=%20#ver,https://aportaya.example/Promo?a=1&b=%20#ver",
        "https://xn--caete-rta.example/x,https://xn--caete-rta.example/x",
    })
    @DisplayName("correcto: se normalizan esquema, dominio y puerto; el camino queda como se escribio")
    void admitidos(String escrito, String guardado) throws Exception {
        assertThat(DestinoDeEnlace.de(escrito).url()).isEqualTo(guardado);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "http://aportaya.example|NO_ES_HTTPS",
                "javascript:alert(1)|NO_ES_HTTPS",
                "aportaya://billetera|NO_ES_HTTPS",
                "//otro.example|NO_ES_HTTPS",
                "aportaya.example|NO_ES_HTTPS",
                "https:aportaya.example|MAL_FORMADO",
                "https:///otro.example|MAL_FORMADO",
                "https://aportaya.example@otro.example|CON_CREDENCIALES",
                "https://aportaya.example:clave@otro.example/x|CON_CREDENCIALES",
                "https://aportaya.example\\@otro.example|CARACTER_NO_ADMITIDO",
                "https://aportaya.example/con espacio|CARACTER_NO_ADMITIDO",
                "https://cañete.example|CARACTER_NO_ADMITIDO",
                "https://aportaya.example:8443|CON_PUERTO",
                "https://127.0.0.1/x|DOMINIO_NO_PUBLICO",
                "https://2130706433/x|DOMINIO_NO_PUBLICO",
                "https://[::1]/x|DOMINIO_NO_PUBLICO",
                "https://localhost/x|DOMINIO_NO_PUBLICO",
                "https://nucleo-financiero/x|DOMINIO_NO_PUBLICO",
                "https://base.internal/x|DOMINIO_NO_PUBLICO",
                "https://aportaya.example./x|DOMINIO_NO_PUBLICO",
            })
    @DisplayName("invalido: lo que no es https a un dominio publico, o que dos navegadores leerian distinto")
    void rechazados(String escrito, DestinoDeEnlace.Razon razon) {
        assertThatExceptionOfType(DestinoDeEnlace.NoAdmitido.class)
                .isThrownBy(() -> DestinoDeEnlace.de(escrito))
                .satisfies(e -> assertThat(e.razon()).isEqualTo(razon));
    }

    @Test
    @DisplayName("limite: 2048 caracteres entran y 2049 no")
    void largo() throws Exception {
        String base = "https://aportaya.example/";
        String justo = base + "a".repeat(DestinoDeEnlace.LARGO_MAXIMO - base.length());
        assertThat(DestinoDeEnlace.de(justo).url()).hasSize(DestinoDeEnlace.LARGO_MAXIMO);
        assertThatExceptionOfType(DestinoDeEnlace.NoAdmitido.class).isThrownBy(() -> DestinoDeEnlace.de(justo + "a"));
        assertThatExceptionOfType(DestinoDeEnlace.NoAdmitido.class).isThrownBy(() -> DestinoDeEnlace.de(" "));
    }

    @ParameterizedTest
    @CsvSource({
        "https://aportaya.example/x,true",
        "https://promo.aportaya.example/x,false",
        "https://aportaya.example.otro.com/x,false",
        "https://noaportaya.example/x,false",
    })
    @DisplayName("la lista permitida compara el dominio exacto: ni subdominios ni parecidos")
    void listaExacta(String destino, boolean permitido) throws Exception {
        assertThat(configuracion.permitido(DestinoDeEnlace.de(destino))).isEqualTo(permitido);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                BASE + "/e/abc",
                BASE + "/q/abc?x=1",
                BASE + "/%65/abc",
                BASE + "/%2565/abc",
                BASE + "/./e/abc",
                BASE + "//e/abc",
                BASE + "/x/../q/abc",
                BASE + "/x%2F..%2Fq/abc",
                BASE + "/api/v1/enlaces/ir/abc",
                "https://aportaya.example/api/v1/%65nlaces/ir/abc",
            })
    @DisplayName("un destino que es otro enlace corto nuestro se reconoce, lo escriban como lo escriban")
    void sinCadenas(String destino) throws Exception {
        assertThat(configuracion.esUnEnlaceCorto(DestinoDeEnlace.de(destino))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                BASE,
                BASE + "/ayuda",
                BASE + "/g/abc",
                BASE + "/e",
                "https://aportaya.example/e/abc",
                BASE + "/100%25",
            })
    @DisplayName("el resto de nuestro sitio si es un destino")
    void nuestroSitioSi(String destino) throws Exception {
        assertThat(configuracion.esUnEnlaceCorto(DestinoDeEnlace.de(destino))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://ir.example", "ir.example", "https://ir.example/x", "https://u@ir.example", "::"})
    @DisplayName("configuracion: un dominio de enlaces mal escrito no arranca")
    void baseInvalida(String base) {
        assertThatIllegalStateException().isThrownBy(() -> new ConfiguracionDeEnlaces(base, List.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"*.example.com", "https://example.com", "localhost", "10.0.0.1"})
    @DisplayName("configuracion: la lista solo admite dominios exactos")
    void listaInvalida(String dominio) {
        assertThatIllegalStateException().isThrownBy(() -> new ConfiguracionDeEnlaces("", List.of(dominio)));
    }

    @Test
    @DisplayName("configuracion: sin dominio no hay direccion ni QR, y nada queda permitido")
    void vacia() throws Exception {
        var sin = new ConfiguracionDeEnlaces("", List.of());
        assertThat(sin.urlCorta("x")).isEmpty();
        assertThat(sin.urlDelQr("x")).isEmpty();
        assertThat(sin.permitido(DestinoDeEnlace.de("https://aportaya.example")))
                .isFalse();
        assertThat(configuracion.urlCorta("x")).contains(BASE + "/e/x");
        assertThat(configuracion.urlDelQr("x")).contains(BASE + "/q/x");
    }

    @Test
    @DisplayName("el codigo es al azar y con forma fija")
    void codigos() {
        Set<String> vistos = new HashSet<>();
        for (int i = 0; i < 2_000; i++) {
            vistos.add(CodigoDeEnlace.nuevo());
        }
        assertThat(vistos).hasSize(2_000).allMatch(CodigoDeEnlace::tieneForma);
        assertThat(CodigoDeEnlace.tieneForma("0OIl111111")).isFalse();
        assertThat(CodigoDeEnlace.tieneForma("abc")).isFalse();
        assertThat(CodigoDeEnlace.tieneForma(null)).isFalse();
    }
}
