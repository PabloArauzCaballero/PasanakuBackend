package bo.aportaya.plataforma.web.errores;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Lo que llega bien escrito y no es un dato es 400 {@code AP-VAL-02}; lo que se parece y si lo es, pasa. */
@PruebaWeb(ControladorDeEnsayo.class)
class EntradaIlegibleWebTest {

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @DisplayName("cuerpo: un nulo dentro de una lista, un caracter partido o un año de mas de cuatro cifras es 400")
    @ValueSource(
            strings = {
                "{\"textos\":[null]}",
                "{\"unicos\":[\"a\",null]}",
                "{\"textos\":[\"\\ud800\"]}",
                "{\"textos\":[\"a\\udc00b\"]}",
                "{\"dia\":\"+999999999-12-31\"}",
                "{\"dia\":\"0000-01-01\"}",
                "{\"instante\":\"+10000-01-01T00:00:00Z\"}"
            })
    void cuerpoIlegible(String cuerpo) throws Exception {
        mvc.perform(post("/ensayo/lectura")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
    }

    @ParameterizedTest
    @DisplayName("cuerpo: una lista vacia o nula, un emoji entero, y el primer y el ultimo dia del calendario pasan")
    @ValueSource(
            strings = {
                "{\"textos\":[]}",
                "{\"textos\":null}",
                "{\"textos\":[\"\\ud83d\\ude00 ñ\"]}",
                "{\"dia\":\"0001-01-01\"}",
                "{\"dia\":\"9999-12-31\",\"instante\":\"9999-12-31T23:59:59Z\"}"
            })
    void cuerpoLegible(String cuerpo) throws Exception {
        mvc.perform(post("/ensayo/lectura")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @DisplayName("consulta: la fecha se lee igual que siempre, y solo con un año de cuatro cifras")
    @CsvSource({"2026-02-28,200", "9999-12-31,200", "+999999999-12-31,400", "-0001-01-01,400", "2026-02-31,400"})
    void fechaDeLaConsulta(String dia, int estado) throws Exception {
        mvc.perform(get("/ensayo/dia").param("dia", dia).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().is(estado));
    }

    @Test
    @DisplayName(
            "archivo: el que supera el limite es 413 AP-VAL-02, y el envio ilegible o sin la parte es 400 AP-VAL-02")
    void archivos() throws Exception {
        mvc.perform(get("/ensayo/archivo-enorme").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        mvc.perform(get("/ensayo/archivo-ilegible").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        mvc.perform(get("/ensayo/archivo-ausente").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
    }
}
