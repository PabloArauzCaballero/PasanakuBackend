package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Recurso AJENO en las seis rutas de reseñas y sugerencias (matriz negativa, H1.S1.M2): el caso de uso decide el
 * objeto (BOLA) y el controlador lo traduce a 404 {@code AP-VAL-05} sin contar si existe. El rechazo contra la base lo
 * prueban {@code CU141RechazosTest} y {@code CU142RechazosTest}. Datos SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class ResenasAjenasWebTest {

    private static final UUID ID = UUID.fromString("e0000000-0000-4000-8000-0000000000a1");
    private static final String CLAVE = "e0000000-0000-4000-8000-0000000000f1";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU110AltaDeAnunciante cu110;

    @MockitoBean
    private CU111CrearCampana cu111;

    @MockitoBean
    private CU112ModerarPieza cu112;

    @MockitoBean
    private CU113EntregarAnuncio cu113;

    @MockitoBean
    private CU114LiquidarPublicidad cu114;

    @MockitoBean
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private CU141CalificarCompra cu141;

    @MockitoBean
    private CU142SugerirAlSocio cu142;

    private ResultActions post(String ruta, String cuerpo) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(ruta)
                .with(Sesiones.como("PARTICIPANTE"))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private ResultActions get(String ruta) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(ruta).with(Sesiones.como("PARTICIPANTE")));
    }

    @Test
    @DisplayName("BOLA · 404 sin contar por qué en las seis rutas con recurso ajeno de reseñas y sugerencias")
    void recursoAjeno() throws Exception {
        doThrow(new NoEncontrado()).when(cu141).calificar(any(), anyString(), any(), any());
        doThrow(new NoEncontrado()).when(cu141).responder(any(), anyString(), anyString(), any());
        doThrow(new NoEncontrado()).when(cu141).denunciar(any(), anyString(), anyString(), any(), any());
        doThrow(new NoEncontrado()).when(cu141).deLaPublicacion(any(), any(), any(), any());
        doThrow(new NoEncontrado()).when(cu141).delSocio(any(), any(), any(), any());
        doThrow(new NoEncontrado()).when(cu142).sugerir(any(), anyString(), any(), any());

        post(
                        "/publicidad/compras/" + ID + "/resena",
                        "{\"estrellasProducto\":5,\"estrellasSocio\":4,\"texto\":\"Rico\"}")
                .andExpect(status().isNotFound());
        post("/publicidad/resenas/" + ID + "/respuesta", "{\"texto\":\"Gracias\"}")
                .andExpect(status().isNotFound());
        post("/publicidad/resenas/" + ID + "/denuncia", "{\"motivo\":\"OFENSIVA\"}")
                .andExpect(status().isNotFound());
        post("/publicidad/socios/" + ID + "/sugerencias", "{\"tipo\":\"PRODUCTO\",\"estrellas\":5,\"texto\":\"Té\"}")
                .andExpect(status().isNotFound());
        get("/publicidad/catalogo/" + ID + "/resenas")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
        get("/publicidad/socios/" + ID + "/resenas")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }
}
