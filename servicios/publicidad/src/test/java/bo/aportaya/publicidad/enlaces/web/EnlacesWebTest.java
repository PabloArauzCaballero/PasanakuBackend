package bo.aportaya.publicidad.enlaces.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.enlaces.aplicacion.AbrirEnlace;
import bo.aportaya.publicidad.enlaces.aplicacion.CU185AdministrarEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.EnlaceNoEncontrado;
import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import bo.aportaya.publicidad.enlaces.dominio.EnlaceAbierto;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.aplicacion.ContadorDeAperturas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarAperturas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeTiendas;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-185 · el contrato HTTP y quien puede que. Los casos de uso son dobles; la persistencia la prueba CU185Test. */
@PruebaWeb(EnlacesController.class)
class EnlacesWebTest {

    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-12-25T12:00:00Z");
    private static final UUID ID = UUID.randomUUID();
    private static final UUID PROPUESTA = UUID.randomUUID();
    private static final String GESTIONAR = "ENLACES_GESTIONAR";
    private static final String APROBAR = "ENLACES_APROBAR";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU185AdministrarEnlaces cu185;

    @MockitoBean
    private ConsultarEnlaces consultas;

    @MockitoBean
    private AbrirEnlace abrir;

    @MockitoBean
    private ConfiguracionDeEnlaces configuracion;

    @MockitoBean
    private ContadorDeAperturas contador;

    @MockitoBean
    private ConsultarAperturas aperturas;

    @MockitoBean
    private ConfiguracionDeTiendas tiendas;

    @BeforeEach
    void dobles() {
        when(consultas.ahora()).thenReturn(AHORA);
        when(tiendas.destino(any(), any(), any())).thenAnswer(i -> i.getArgument(0));
        when(configuracion.urlCorta(any())).thenReturn(Optional.of("https://ir.example/e/abc"));
        when(configuracion.urlDelQr(any())).thenReturn(Optional.of("https://ir.example/q/abc"));
    }

    private static Enlace enlace(UUID propuestaPor) {
        return new Enlace(
                ID,
                "abc",
                "Cartel",
                "https://aportaya.example",
                "ACTIVO",
                AHORA.minusDays(1),
                3,
                UUID.randomUUID(),
                AHORA.minusDays(9),
                AHORA.minusDays(1),
                "WEB",
                Optional.of(new Enlace.Propuesta(
                        PROPUESTA, "https://otro.example/x", "otro.example", null, propuestaPor, AHORA)));
    }

    private static MockHttpServletRequestBuilder escribir(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    private static MockHttpServletRequestBuilder crear() {
        return escribir(post("/enlaces"), "{\"nombre\":\"Cartel\",\"destino\":\"https://a.example\"}");
    }

    private static MockHttpServletRequestBuilder decidir() {
        return escribir(post("/enlaces/{e}/destinos/{p}/decision", ID, PROPUESTA), "{\"decision\":\"APROBAR\"}");
    }

    @Test
    @DisplayName("publica: sin sesion redirige con 302, sin cache y sin decirle al destino de donde viene")
    void redirige() throws Exception {
        when(abrir.abrir(eq("abc"), any())).thenReturn(Optional.of(abierto("https://aportaya.example/x?a=1#y")));
        mvc.perform(get("/enlaces/ir/abc"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://aportaya.example/x?a=1#y"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(content().string(""));
    }

    private static EnlaceAbierto abierto(String destino) {
        return new EnlaceAbierto(ID, destino, "WEB");
    }

    @Test
    @DisplayName("publica: cuenta clic o escaneo, y marca aparte la vista previa; si no hay destino no cuenta")
    void cuenta() throws Exception {
        when(abrir.abrir(eq("abc"), any())).thenReturn(Optional.of(abierto("https://aportaya.example/x")));
        mvc.perform(get("/enlaces/ir/abc").header("User-Agent", "Mozilla/5.0"));
        mvc.perform(get("/enlaces/ir/abc?via=qr").header("User-Agent", "Mozilla/5.0"));
        mvc.perform(get("/enlaces/ir/abc").header("User-Agent", "Mozilla/5.0").header("X-Metodo-Original", "HEAD"));
        var contadas = org.mockito.ArgumentCaptor.forClass(Apertura.class);
        org.mockito.Mockito.verify(contador, org.mockito.Mockito.times(3)).contar(contadas.capture(), any());
        org.assertj.core.api.Assertions.assertThat(contadas.getAllValues())
                .containsExactly(
                        new Apertura(Apertura.ENLACE, ID, Apertura.CLIC, false),
                        new Apertura(Apertura.ENLACE, ID, Apertura.ESCANEO, false),
                        new Apertura(Apertura.ENLACE, ID, Apertura.CLIC, true));

        org.mockito.Mockito.clearInvocations(contador);
        when(abrir.abrir(any(), any())).thenReturn(Optional.empty());
        mvc.perform(get("/enlaces/ir/nada"));
        verifyNoInteractions(contador);
    }

    @Test
    @DisplayName("matriz negativa: las estadisticas piden uno de los dos permisos")
    void estadisticas() throws Exception {
        nadieEntra(get("/enlaces/{e}/estadisticas", ID), "PUBLICIDAD_ANUNCIANTES");
        mvc.perform(get("/enlaces/{e}/estadisticas", ID)).andExpect(status().isUnauthorized());
        verifyNoInteractions(aperturas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"*/*", "text/html", "application/json", "image/webp"})
    @DisplayName("publica: sin destino, una pagina que se entiende, pida lo que pida el navegador")
    void noDisponible(String acepta) throws Exception {
        when(abrir.abrir(any(), any())).thenReturn(Optional.empty());
        mvc.perform(get("/enlaces/ir/{c}", "<script>").header("Accept", acepta))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("Este enlace no está disponible")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("<script>"))))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    @DisplayName("publica: un codigo larguisimo recibe la misma pagina, no un error de la API")
    void codigoLarguisimo() throws Exception {
        when(abrir.abrir(any(), any())).thenReturn(Optional.empty());
        mvc.perform(get("/enlaces/ir/{c}", "a".repeat(500)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }

    @Test
    @DisplayName("ver: la situacion sale de la fecha y dice si la propuesta es de quien mira")
    void ver() throws Exception {
        when(consultas.uno(eq(ID), any())).thenReturn(enlace(Sesiones.USUARIO));
        mvc.perform(get("/enlaces/{e}", ID).with(Sesiones.como("BACKOFFICE", APROBAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacion").value("VENCIDO"))
                .andExpect(jsonPath("$.urlDelQr").value("https://ir.example/q/abc"))
                .andExpect(jsonPath("$.propuestaPendiente.laPropuseYo").value(true))
                .andExpect(jsonPath("$.propuestaPendiente.anfitrion").value("otro.example"));
        mvc.perform(get("/enlaces/{e}", ID).with(Sesiones.comoOtro("BACKOFFICE", APROBAR)))
                .andExpect(jsonPath("$.propuestaPendiente.laPropuseYo").value(false));
    }

    @Test
    @DisplayName("listar: devuelve el cursor solo si hay mas")
    void listar() throws Exception {
        var pagina = new ConsultarEnlaces.Pagina<>(List.of(enlace(UUID.randomUUID())), true);
        when(consultas.listar(eq("PAUSADO"), eq(true), eq(1), any(), any(), any()))
                .thenReturn(pagina);
        mvc.perform(get("/enlaces?situacion=PAUSADO&porAprobar=true&limite=1")
                        .with(Sesiones.como("BACKOFFICE", GESTIONAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.proximoId").value(ID.toString()));
    }

    @Test
    @DisplayName("crear: 201; un destino rechazado sale 422 con el campo y la razon")
    void creacion() throws Exception {
        when(cu185.crear(any(), any(), any(), any(), any(), any())).thenReturn(enlace(UUID.randomUUID()));
        mvc.perform(crear().with(Sesiones.como("BACKOFFICE", GESTIONAR))).andExpect(status().isCreated());

        when(cu185.crear(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(
                        CodigoError.de(185, 1), "no", Map.of("campo", "destino", "razon", "NO_ES_HTTPS")));
        mvc.perform(crear().with(Sesiones.como("BACKOFFICE", GESTIONAR)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU185-01"))
                .andExpect(jsonPath("$.detalle.razon").value("NO_ES_HTTPS"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"destino\":\"https://a.example\"}",
                "{\"nombre\":\"    \",\"destino\":\"https://a.example\"}",
                "{\"nombre\":\"Cartel\",\"destino\":\"https://a.example\",\"estado\":\"ACTIVO\"}",
                "{\"nombre\":\"Cartel\",\"destino\":\"https://a.example\",\"codigo\":\"elegido\"}",
            })
    @DisplayName("crear: falta algo, viene en blanco o trae un campo que no se elige → 400 y no se crea nada")
    void cuerpoInvalido(String cuerpo) throws Exception {
        mvc.perform(escribir(post("/enlaces"), cuerpo).with(Sesiones.como("BACKOFFICE", GESTIONAR)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu185);
    }

    @Test
    @DisplayName("un enlace que no existe es 404 con su codigo")
    void inexistente() throws Exception {
        when(cu185.editar(any(), any(), any(), any(), anyInt(), any())).thenThrow(new EnlaceNoEncontrado());
        mvc.perform(escribir(put("/enlaces/{e}", ID), "{\"nombre\":\"Cartel\",\"version\":1}")
                        .with(Sesiones.como("BACKOFFICE", GESTIONAR)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU185-09"));
    }

    private void nadieEntra(MockHttpServletRequestBuilder pedido, String... permisosQueNoAlcanzan) throws Exception {
        mvc.perform(pedido.with(Sesiones.como("BACKOFFICE", permisosQueNoAlcanzan)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("matriz negativa: quien solo aprueba no crea, edita, propone ni pausa")
    void aprobadorNoGestiona() throws Exception {
        nadieEntra(crear(), APROBAR);
        mvc.perform(escribir(put("/enlaces/{enlaceId}", ID), "{\"nombre\":\"Cartel\",\"version\":1}")
                        .with(Sesiones.como("BACKOFFICE", APROBAR)))
                .andExpect(status().isForbidden());
        mvc.perform(escribir(
                                post("/enlaces/{enlaceId}/destinos", ID),
                                "{\"destino\":\"https://a.example\",\"version\":1}")
                        .with(Sesiones.como("BACKOFFICE", APROBAR)))
                .andExpect(status().isForbidden());
        mvc.perform(escribir(post("/enlaces/{enlaceId}/estado", ID), "{\"estado\":\"ACTIVO\",\"version\":1}")
                        .with(Sesiones.como("BACKOFFICE", APROBAR)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu185);
    }

    @Test
    @DisplayName("matriz negativa: quien solo administra no aprueba, y un participante no entra a nada")
    void gestorNoAprueba() throws Exception {
        nadieEntra(decidir(), GESTIONAR);
        nadieEntra(decidir(), "PARTICIPANTE");
        mvc.perform(escribir(
                        post("/enlaces/{enlaceId}/destinos/{propuestaId}/decision", ID, PROPUESTA),
                        "{\"decision\":\"APROBAR\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu185);
    }

    @Test
    @DisplayName("matriz negativa: leer pide uno de los dos permisos")
    void lectura() throws Exception {
        nadieEntra(get("/enlaces"), "PUBLICIDAD_ANUNCIANTES");
        mvc.perform(get("/enlaces/{enlaceId}", ID).with(Sesiones.como("BACKOFFICE", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/enlaces/{enlaceId}/historial", ID)
                        .with(Sesiones.como("BACKOFFICE", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }
}
