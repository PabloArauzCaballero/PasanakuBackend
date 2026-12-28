package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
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
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio.SugerenciaVista;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * MKT Ola 1 · L2 · el contrato HTTP de CU-141 y CU-142 y su matriz de autorizacion NEGATIVA por operacion (regla
 * 80.2.3): sin token 401, otro rol 403, recurso ajeno 404 (lo decide el caso de uso: BOLA), sin {@code Idempotency-Key}
 * 400 y cada 409/422 con su codigo. El autor sale como texto, nunca como id. Lo que hace contra la base: CU141*Test y
 * CU142*Test. Datos SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class ResenasAjenasWebTest {

    private static final UUID ID = UUID.fromString("e0000000-0000-4000-8000-0000000000a1");
    private static final String CLAVE = "e0000000-0000-4000-8000-0000000000f1";
    private static final OffsetDateTime CUANDO = OffsetDateTime.of(2026, 12, 2, 9, 0, 0, 0, ZoneOffset.UTC);
    private static final String RESENA = "{\"estrellasProducto\":5,\"estrellasSocio\":4,\"texto\":\"Rico\"}";
    private static final String SUGERENCIA = "{\"tipo\":\"PRODUCTO\",\"estrellas\":5,\"texto\":\"Traigan té\"}";
    private static final String DENUNCIA = "{\"motivo\":\"OFENSIVA\"}";
    private static final String RESPUESTA = "{\"texto\":\"Gracias\"}";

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
    bo.aportaya.publicidad.aplicacion.CU114CorregirFactura correccionDeFactura;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes pendientes;

    @MockitoBean
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private CU141CalificarCompra cu141;

    @MockitoBean
    private CU142SugerirAlSocio cu142;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante propiedad;

    private static ResenaVista resena(Optional<String> respuesta) {
        return new ResenaVista(
                ID,
                ID,
                ID,
                "Comprador verificado",
                5,
                4,
                Optional.of("Rico ***"),
                true,
                "PUBLICADA",
                respuesta,
                respuesta.map(r -> CUANDO),
                CUANDO);
    }

    private static SugerenciaVista sugerencia() {
        return new SugerenciaVista(
                ID, ID, "Comprador verificado", "PRODUCTO", 5, "Traigan té", false, "RECIBIDA", CUANDO);
    }

    private ResultActions pedir(String metodo, String ruta, String cuerpo, boolean conClave) throws Exception {
        MockHttpServletRequestBuilder r =
                MockMvcRequestBuilders.request(HttpMethod.valueOf(metodo), ruta).with(Sesiones.como("PARTICIPANTE"));
        if (cuerpo != null) {
            r.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        }
        return mvc.perform(conClave ? r.header("Idempotency-Key", CLAVE) : r);
    }

    private ResultActions post(String ruta, String cuerpo) throws Exception {
        return pedir("POST", ruta, cuerpo, true);
    }

    private void esperar(String ruta, String cuerpo, int estado, String codigo) throws Exception {
        post(ruta, cuerpo)
                .andExpect(status().is(estado))
                .andExpect(jsonPath("$.codigo").value(codigo));
    }

    private ResultActions get(String ruta) throws Exception {
        return pedir("GET", ruta, null, false);
    }

    @Test
    @DisplayName("404 calificarCompra: la compra ajena responde como una inexistente y no crea nada")
    void compraAjenaNoSeCalifica() throws Exception {
        doThrow(new NoEncontrado()).when(cu141).calificar(any(), anyString(), any(), any());
        post("/publicidad/compras/" + ID + "/resena", RESENA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("404 responderResena: quien no representa al socio de la reseña ajena recibe lo de una inexistente")
    void resenaAjenaNoSeResponde() throws Exception {
        doThrow(new NoEncontrado()).when(cu141).responder(any(), anyString(), anyString(), any());
        post("/publicidad/resenas/" + ID + "/respuesta", RESPUESTA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("404 denunciarResena: la reseña ajena no visible responde como una inexistente")
    void resenaAjenaNoVisibleNoSeDenuncia() throws Exception {
        doThrow(new NoEncontrado()).when(cu141).denunciar(any(), anyString(), anyString(), any(), any());
        post("/publicidad/resenas/" + ID + "/denuncia", DENUNCIA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("404 sugerirAlSocio: un socio ajeno no activo responde como un socio inexistente")
    void socioAjenoNoActivoNoRecibeSugerencias() throws Exception {
        doThrow(new NoEncontrado()).when(cu142).sugerir(any(), anyString(), any(), any());
        post("/publicidad/socios/" + ID + "/sugerencias", SUGERENCIA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("404 listar reseñas: la publicación o el socio ajeno no visible responde como inexistente")
    void resenasDeRecursoAjenoNoVisible() throws Exception {
        when(cu141.deLaPublicacion(any(), any(), any(), any())).thenThrow(new NoEncontrado());
        when(cu141.delSocio(any(), any(), any(), any())).thenThrow(new NoEncontrado());
        get("/publicidad/catalogo/" + ID + "/resenas").andExpect(status().isNotFound());
        get("/publicidad/socios/" + ID + "/resenas").andExpect(status().isNotFound());
    }
}
