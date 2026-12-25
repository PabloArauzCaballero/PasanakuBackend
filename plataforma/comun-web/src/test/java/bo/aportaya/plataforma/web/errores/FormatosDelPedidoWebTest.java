package bo.aportaya.plataforma.web.errores;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Lo que quien llama puede corregir sale como 4xx con su codigo, y nunca como 500. */
@PruebaWeb(ControladorDeArchivosDeEnsayo.class)
class FormatosDelPedidoWebTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("400: subir sin el archivo, con o sin formulario")
    void sinArchivo() throws Exception {
        mvc.perform(multipart("/ensayo/archivos"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        mvc.perform(post("/ensayo/archivos"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        mvc.perform(multipart("/ensayo/archivos").file("archivo", new byte[] {1}))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("413: un archivo que supera el tope no se confunde con uno ausente")
    void demasiadoGrande() throws Exception {
        mvc.perform(post("/ensayo/archivos/enorme"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
    }

    @Test
    @DisplayName("406: pedir solo JSON a una ruta que da un PDF, con el error legible")
    void formatoNoDisponible() throws Exception {
        mvc.perform(get("/ensayo/archivos").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-06"));
        mvc.perform(get("/ensayo/archivos").accept(MediaType.IMAGE_PNG))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-06"));
        mvc.perform(get("/ensayo/archivos").accept(MediaType.APPLICATION_PDF)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("una direccion web con largo maximo: la que entra pasa y la larga es 400 con su campo")
    void largoDeUnaDireccion() throws Exception {
        for (var caso :
                new Object[][] {{"https://ejemplo.invalid/abcdef", 200}, {"https://ejemplo.invalid/abcdefg", 400}}) {
            mvc.perform(post("/ensayo/direcciones")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"direccion\":\"" + caso[0] + "\"}"))
                    .andExpect(status().is((int) caso[1]));
        }
        mvc.perform(post("/ensayo/direcciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"direccion\":\"https://ejemplo.invalid/abcdefg\"}"))
                .andExpect(jsonPath("$.detalle.direccion").exists());
        mvc.perform(post("/ensayo/direcciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }
}
