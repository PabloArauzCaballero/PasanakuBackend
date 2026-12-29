package bo.aportaya.publicidad.enlaces.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.enlaces.aplicacion.CU186AdministrarPaginas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDePaginas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarAperturas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarPaginas;
import bo.aportaya.publicidad.enlaces.aplicacion.ContadorDeAperturas;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.dominio.Bloque;
import bo.aportaya.publicidad.enlaces.dominio.PaginaPublicada;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-186 · quien puede que, y lo que sale sin sesion. La persistencia la prueba CU186Test. */
@PruebaWeb(PaginasDeEnlacesController.class)
class PaginasDeEnlacesWebTest {

    private static final UUID ID = UUID.randomUUID();
    private static final UUID BOTON = UUID.fromString("e0000000-0000-4000-8000-0000000000b0");
    private static final UUID VERSION = UUID.randomUUID();
    private static final String GESTIONAR = "ENLACES_GESTIONAR";
    private static final String APROBAR = "ENLACES_APROBAR";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU186AdministrarPaginas cu186;

    @MockitoBean
    private ConsultarPaginas consultas;

    @MockitoBean
    private ConfiguracionDePaginas configuracion;

    @MockitoBean
    private ContadorDeAperturas contador;

    @MockitoBean
    private ConsultarAperturas aperturas;

    private static MockHttpServletRequestBuilder escribir(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("publica: solo posicion, tipo y texto; los destinos no viajan; sin cache y sin indexar")
    void publica() throws Exception {
        var bloques = List.of(
                new Bloque(Bloque.TITULO, "<script>x</script>", null),
                new Bloque(Bloque.ENLACE, "Entrá", "https://secreto.example/y"));
        when(consultas.publicada(eq("abc"), any())).thenReturn(Optional.of(new PaginaPublicada(ID, bloques)));
        mvc.perform(get("/paginas-de-enlaces/publicas/abc").header("User-Agent", "Mozilla/5.0"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("X-Robots-Tag", "noindex"))
                .andExpect(jsonPath("$.bloques[0].texto").value("<script>x</script>"))
                .andExpect(jsonPath("$.bloques[1].posicion").value(1))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("secreto"))));
        verify(contador).contar(eq(new Apertura(Apertura.PAGINA, ID, Apertura.VISTA, false)), any());
    }

    @Test
    @DisplayName("publica: un boton redirige y cuenta un clic; sin pagina, 404 y no cuenta")
    void boton() throws Exception {
        when(consultas.destinoDeBloque(eq("abc"), eq(BOTON), any()))
                .thenReturn(Optional.of(new ConsultarPaginas.BloqueAbierto(ID, "https://aportaya.example/z")));
        mvc.perform(get("/paginas-de-enlaces/publicas/abc/bloques/{b}", BOTON).header("User-Agent", "Mozilla/5.0"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://aportaya.example/z"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
        verify(contador).contar(eq(new Apertura(Apertura.PAGINA, ID, Apertura.CLIC, false)), any());

        org.mockito.Mockito.clearInvocations(contador);
        // La ruta vieja, por posicion, ve la misma pagina «no disponible».
        mvc.perform(get("/paginas-de-enlaces/publicas/abc/bloques/{b}", "1"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("text/html"));
        mvc.perform(get("/paginas-de-enlaces/publicas/abc/bloques/{b}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/paginas-de-enlaces/publicas/nada")).andExpect(status().isNotFound());
        verifyNoInteractions(contador);
    }

    @Test
    @DisplayName("matriz negativa: sin sesion 401, quien solo aprueba no edita ni publica, quien administra no aprueba")
    void permisos() throws Exception {
        var guardar = escribir(put("/paginas-de-enlaces/{p}", ID), "{\"nombre\":\"a\",\"bloques\":[],\"version\":1}");
        mvc.perform(guardar.with(Sesiones.como("BACKOFFICE", APROBAR))).andExpect(status().isForbidden());
        mvc.perform(escribir(post("/paginas-de-enlaces"), "{\"nombre\":\"a\"}")
                        .with(Sesiones.como("BACKOFFICE", APROBAR)))
                .andExpect(status().isForbidden());
        mvc.perform(escribir(post("/paginas-de-enlaces/{p}/publicacion", ID), "{\"version\":1}")
                        .with(Sesiones.como("BACKOFFICE", APROBAR)))
                .andExpect(status().isForbidden());
        mvc.perform(escribir(post("/paginas-de-enlaces/{p}/versiones/{v}/restauracion", ID, VERSION), "{\"version\":1}")
                        .with(Sesiones.como("BACKOFFICE", APROBAR)))
                .andExpect(status().isForbidden());
        mvc.perform(escribir(
                                post("/paginas-de-enlaces/{p}/versiones/{v}/decision", ID, VERSION),
                                "{\"decision\":\"APROBAR\"}")
                        .with(Sesiones.como("BACKOFFICE", GESTIONAR)))
                .andExpect(status().isForbidden());
        for (String ruta : List.of("", "/" + ID, "/" + ID + "/versiones", "/" + ID + "/estadisticas")) {
            mvc.perform(get("/paginas-de-enlaces" + ruta)).andExpect(status().isUnauthorized());
            mvc.perform(get("/paginas-de-enlaces" + ruta).with(Sesiones.como("BACKOFFICE", "PUBLICIDAD_ANUNCIANTES")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu186, aperturas);
    }

    @Test
    @DisplayName("matriz negativa por ruta: una pagina ajena a los permisos no se lee")
    void lecturaAjena() throws Exception {
        var ajeno = Sesiones.como("BACKOFFICE", "PUBLICIDAD_ANUNCIANTES");
        mvc.perform(get("/paginas-de-enlaces/{paginaId}", ID).with(ajeno)).andExpect(status().isForbidden());
        mvc.perform(get("/paginas-de-enlaces/{paginaId}/versiones", ID).with(ajeno))
                .andExpect(status().isForbidden());
        mvc.perform(get("/paginas-de-enlaces/{paginaId}/estadisticas", ID).with(ajeno))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas, aperturas);
    }

    @Test
    @DisplayName("publica: un codigo que no existe o no tiene publicado es 404, sin distinguir cual")
    void publicaInexistente() throws Exception {
        mvc.perform(get("/paginas-de-enlaces/publicas/{codigo}", "nada")).andExpect(status().isNotFound());
        mvc.perform(get("/paginas-de-enlaces/publicas/{codigo}/bloques/{bloqueId}", "nada", BOTON))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("un bloque con un tipo o un campo que no existe es 400 y no se guarda")
    void cuerpoInvalido() throws Exception {
        for (String bloque : List.of(
                "{\"tipo\":\"HTML\",\"texto\":\"a\"}", "{\"tipo\":\"TITULO\",\"texto\":\"a\",\"estilo\":\"x\"}")) {
            mvc.perform(escribir(
                                    put("/paginas-de-enlaces/{p}", ID),
                                    "{\"nombre\":\"a\",\"bloques\":[" + bloque + "],\"version\":1}")
                            .with(Sesiones.como("BACKOFFICE", GESTIONAR)))
                    .andExpect(status().isBadRequest());
        }
        verify(cu186, org.mockito.Mockito.never()).guardar(any(), any(), any(), anyInt(), any());
    }
}
