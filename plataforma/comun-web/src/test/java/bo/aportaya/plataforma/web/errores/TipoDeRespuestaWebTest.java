package bo.aportaya.plataforma.web.errores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Lo que el cliente dice que acepta ({@code Accept}) nunca vuelve una respuesta en un 5xx: ni al pedir algo que la ruta no
 * da, ni cuando el que tiene que salir es un error, cuyo cuerpo tambien se negociaba.
 */
@PruebaWeb(ControladorDeEnsayo.class)
class TipoDeRespuestaWebTest {

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest(name = "{0} pidiendo {1}")
    @DisplayName("406 AP-VAL-04 en JSON: el tipo de respuesta que se pide no es el que la ruta da, o esta mal escrito")
    @CsvSource(
            delimiter = '|',
            value = {
                "/ensayo/abierto|text/html",
                "/ensayo/abierto|image/png",
                "/ensayo/abierto|esto no es un tipo",
                "/ensayo/abierto|application/json;q=9",
                "/ensayo/archivo|application/json",
                "/ensayo/archivo|text/html",
                "/ensayo/archivo|esto no es un tipo"
            })
    void tipoNoAdmitido(String ruta, String acepta) throws Exception {
        verificar(get(ruta), acepta, 406, "AP-VAL-04");
    }

    @ParameterizedTest(name = "{0}: {1} {2}")
    @DisplayName("un error conserva su codigo y sale en JSON aunque el cliente solo acepte una imagen")
    @CsvSource({
        "/ensayo/regla-de-negocio,422,AP-CU21-03",
        "/ensayo/solo-rol,403,AP-SEG-01",
        "/ensayo/esta-ruta-no-existe,404,AP-VAL-05",
        "/ensayo/con-parametro,400,AP-VAL-02",
        "/ensayo/fallo-no-previsto,500,AP-INT-01"
    })
    void elErrorNoSeNegocia(String ruta, int estado, String codigo) throws Exception {
        verificar(get(ruta), "image/png", estado, codigo);
        verificar(get(ruta), "esto no es un tipo", estado, codigo);
    }

    @ParameterizedTest
    @DisplayName("el verbo y el cuerpo equivocados conservan 405 y 415")
    @ValueSource(strings = {"image/png", "text/html"})
    void verboYCuerpo(String acepta) throws Exception {
        verificar(post("/ensayo/abierto"), acepta, 405, "AP-VAL-03");
        verificar(post("/ensayo/recursos").contentType(MediaType.TEXT_PLAIN).content("x"), acepta, 415, "AP-VAL-04");
    }

    @ParameterizedTest(name = "{0} pidiendo {1}")
    @DisplayName("lo que se podia pedir se sigue pudiendo")
    @CsvSource(
            delimiter = '|',
            value = {
                "/ensayo/abierto|application/json",
                "/ensayo/abierto|*/*",
                "/ensayo/abierto|text/html,*/*;q=0.1",
                "/ensayo/archivo|image/png",
                "/ensayo/archivo|image/*",
                "/ensayo/archivo|*/*"
            })
    void loAdmitidoSigueIgual(String ruta, String acepta) throws Exception {
        var respuesta = mvc.perform(get(ruta)
                        .header("Accept", acepta)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR")))
                .andReturn()
                .getResponse();
        assertThat(respuesta.getStatus()).isEqualTo(200);
        assertThat(respuesta.getContentType()).startsWith(ruta.endsWith("archivo") ? "image/png" : "application/json");
    }

    private void verificar(MockHttpServletRequestBuilder pedido, String acepta, int estado, String codigo)
            throws Exception {
        var respuesta = mvc.perform(pedido.header("Accept", acepta)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR")))
                .andReturn()
                .getResponse();
        assertThat(respuesta.getStatus()).as("Accept: " + acepta).isEqualTo(estado);
        assertThat(respuesta.getContentType()).startsWith("application/json");
        assertThat(respuesta.getContentAsString()).contains("\"" + codigo + "\"");
    }
}
