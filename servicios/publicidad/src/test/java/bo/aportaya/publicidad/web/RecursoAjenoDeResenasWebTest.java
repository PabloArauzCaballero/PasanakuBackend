package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/**
 * Recurso AJENO (BOLA) de las reseñas y sugerencias: cuando el caso de uso responde que la compra, la reseña, el
 * socio o el expediente no son de quien pregunta (o no existen, sin distinguirlo), el borde devuelve 404 y nunca
 * un 200 ni un 500. El caso de uso está sustituido (Mockito): esto prueba el mapeo HTTP del rechazo y que la ruta
 * lo propaga; la decisión de fondo (de quién es el recurso) vive en CU141*Test, CU142*Test, CU143* y CU150* contra la
 * base. Datos SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class RecursoAjenoDeResenasWebTest {

    private static final UUID AJENO = UUID.fromString("e0000000-0000-4000-8000-0000000000b9");
    private static final String CLAVE = "e0000000-0000-4000-8000-0000000000f9";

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

    private static final String RESENA = "{\"estrellasProducto\":5,\"estrellasSocio\":4,\"texto\":\"Rico\"}";

    @Test
    @DisplayName("404 de la compra ajena al calificar (el 404 no cuenta si existe)")
    void calificarCompraAjena() throws Exception {
        when(cu141.calificar(any(), anyString(), any(), any())).thenThrow(new NoEncontrado());
        mvc.perform(post("/publicidad/compras/" + AJENO + "/resena")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RESENA)
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("404 de la reseña ajena al responder: quien no representa al socio no responde")
    void responderResenaAjena() throws Exception {
        when(cu141.responder(any(), anyString(), anyString(), any())).thenThrow(new NoEncontrado());
        mvc.perform(post("/publicidad/resenas/" + AJENO + "/respuesta")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"texto\":\"Gracias\"}")
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("404 de la reseña no visible al denunciarla")
    void denunciarResenaAjena() throws Exception {
        when(cu141.denunciar(any(), anyString(), anyString(), any(), any())).thenThrow(new NoEncontrado());
        mvc.perform(post("/publicidad/resenas/" + AJENO + "/denuncia")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"OFENSIVA\"}")
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("404 del socio no activo o ajeno al sugerir")
    void sugerirASocioAjeno() throws Exception {
        when(cu142.sugerir(any(), anyString(), any(), any())).thenThrow(new NoEncontrado());
        mvc.perform(post("/publicidad/socios/" + AJENO + "/sugerencias")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"PRODUCTO\",\"estrellas\":5,\"texto\":\"Traigan té\"}")
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("404 de la publicación que no está a la venta al listar sus reseñas")
    void reseñasDePublicacionAjena() throws Exception {
        when(cu141.deLaPublicacion(any(), any(), any(), any())).thenThrow(new NoEncontrado());
        mvc.perform(get("/publicidad/catalogo/" + AJENO + "/resenas").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("404 del socio no activo al listar sus reseñas públicas")
    void resenasDeSocioAjeno() throws Exception {
        when(cu141.delSocio(any(), any(), any(), any())).thenThrow(new NoEncontrado());
        mvc.perform(get("/publicidad/socios/" + AJENO + "/resenas").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNotFound());
    }
}
