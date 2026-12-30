package bo.aportaya.publicidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.CategoriaDeLaFila;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.Pagina;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Categoria;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.FiltroInvalido;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Perfil;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-140 · el contrato HTTP de las rutas nuevas de la tienda (1.3.0): categorias, perfil publico del socio y su
 * catalogo. Matriz negativa: sin token 401, OPERADOR_PUBLICIDAD 403, socio ajeno a la venta (suspendido o inexistente)
 * 404 igual, cada AP-CU140-0x con su 400. El caso de uso es un DOBLE: lo que hace contra la base lo prueban
 * CU140TiendaTest y CU140RechazosTest. Datos SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class TiendaWebTest {

    private static final UUID SOCIO = UUID.fromString("c0000000-0000-4000-8000-0000000000b1");
    private static final String PARTICIPANTE = "PARTICIPANTE";
    private static final List<String> RUTAS = List.of(
            "/publicidad/categorias", "/publicidad/socios/" + SOCIO, "/publicidad/socios/" + SOCIO + "/catalogo");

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
    private bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante propiedad;

    @MockitoBean
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private CU140ExplorarLaTienda cu140;

    private static Perfil perfil() {
        return new Perfil(
                SOCIO,
                "Aliado de demostracion 1",
                Optional.of("https://cdn.ejemplo.invalid/logo.webp"),
                Optional.of("Descripcion sintetica"),
                Optional.of(new CategoriaDeLaFila("ALMACEN", "Almacén y abarrotes")),
                new CalificacionAgregada(0, 0, 0, 1, 0),
                2,
                Optional.of("1.5"),
                3);
    }

    @Test
    @DisplayName("200: las categorias activas, en el orden que da el caso de uso, con su icono")
    void categorias() throws Exception {
        when(cu140.categorias(any()))
                .thenReturn(List.of(
                        new Categoria("ALMACEN", "Almacén y abarrotes", 10, "almacen"),
                        new Categoria("TECNOLOGIA", "Tecnología", 20, "tecnologia")));
        mvc.perform(get("/publicidad/categorias").with(Sesiones.como(PARTICIPANTE, "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].codigo").value("ALMACEN"))
                .andExpect(jsonPath("$.items[0].iconoClave").value("almacen"))
                .andExpect(jsonPath("$.items[1].orden").value(20));
    }

    @Test
    @DisplayName("200: el perfil del socio es la respuesta minima, sin documento, contacto ni compradores")
    void perfilMinimo() throws Exception {
        when(cu140.perfil(eq(SOCIO), any())).thenReturn(Optional.of(perfil()));
        String cuerpo = mvc.perform(
                        get("/publicidad/socios/" + SOCIO).with(Sesiones.como(PARTICIPANTE, "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.socioId").value(SOCIO.toString()))
                .andExpect(jsonPath("$.ventasConfirmadas").value(2))
                .andExpect(jsonPath("$.entregaPromedioDias").value("1.5"))
                .andExpect(jsonPath("$.publicacionesActivas").value(3))
                .andExpect(jsonPath("$.categoriaPrincipal.codigo").value("ALMACEN"))
                .andExpect(jsonPath("$.calificacion.promedio").value("4.0"))
                .andExpect(jsonPath("$.calificacion.cantidad").value(1))
                .andExpect(jsonPath("$.calificacion.distribucion.4").value(1))
                .andExpect(jsonPath("$.calificacion.distribucion.1").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo)
                .doesNotContain("numeroDocumento")
                .doesNotContain("email")
                .doesNotContain("telefono")
                .doesNotContain("representante")
                .doesNotContain("compradaPor");
    }

    @Test
    @DisplayName("200: un socio sin resenas ni entregas tiene promedio y plazo nulos, no cero")
    void perfilSinHistoria() throws Exception {
        when(cu140.perfil(eq(SOCIO), any()))
                .thenReturn(Optional.of(new Perfil(
                        SOCIO,
                        "Aliado nuevo",
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        CalificacionAgregada.vacia(),
                        0,
                        Optional.empty(),
                        0)));
        mvc.perform(get("/publicidad/socios/" + SOCIO).with(Sesiones.como(PARTICIPANTE, "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calificacion.promedio").isEmpty())
                .andExpect(jsonPath("$.calificacion.cantidad").value(0))
                .andExpect(jsonPath("$.entregaPromedioDias").isEmpty())
                .andExpect(jsonPath("$.categoriaPrincipal").isEmpty());
    }

    @Test
    @DisplayName("404: un socio suspendido o inexistente da 404 igual en el perfil y en su catalogo")
    void socioQueNoSeVe() throws Exception {
        when(cu140.perfil(any(), any())).thenReturn(Optional.empty());
        when(cu140.catalogoDelSocio(any(), any(), any())).thenReturn(Optional.empty());
        String perfil = mvc.perform(
                        get("/publicidad/socios/" + SOCIO).with(Sesiones.como(PARTICIPANTE, "BILLETERA_VER")))
                .andExpect(status().isNotFound())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String catalogoDelSocio = mvc.perform(get("/publicidad/socios/" + UUID.randomUUID() + "/catalogo")
                        .with(Sesiones.como(PARTICIPANTE, "BILLETERA_VER")))
                .andExpect(status().isNotFound())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(perfil).isEqualTo(catalogoDelSocio);
    }

    @Test
    @DisplayName("200: el catalogo del socio fija el socio de la ruta y pasa los filtros al caso de uso")
    void catalogoDelSocio() throws Exception {
        when(cu140.catalogoDelSocio(eq(SOCIO), any(), any()))
                .thenReturn(Optional.of(new Pagina(List.of(), Optional.empty(), Optional.empty(), Optional.empty())));
        mvc.perform(get("/publicidad/socios/" + SOCIO + "/catalogo")
                        .param("q", "cafe")
                        .param("orden", "MEJOR_CALIFICADOS")
                        .param("limite", "5")
                        .with(Sesiones.como(PARTICIPANTE, "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.proximoCursor").isEmpty());
        var pedido = ArgumentCaptor.forClass(Consulta.class);
        verify(cu140).catalogoDelSocio(eq(SOCIO), pedido.capture(), any());
        assertThat(pedido.getValue().q()).contains("cafe");
        assertThat(pedido.getValue().orden()).contains("MEJOR_CALIFICADOS");
        assertThat(pedido.getValue().limite()).isEqualTo(5);
        assertThat(pedido.getValue().socio()).isEmpty();
    }

    @Test
    @DisplayName("400 AP-CU140-0x: el catalogo del socio rechaza con el mismo 400 y codigo que el catalogo")
    void rechazosDelCatalogoDelSocio() throws Exception {
        for (int n = 1; n <= 5; n++) {
            String codigo = "AP-CU140-0" + n;
            doThrow(new FiltroInvalido(new CodigoError(codigo), "Mensaje " + n))
                    .when(cu140)
                    .catalogoDelSocio(any(), any(), any());
            mvc.perform(get("/publicidad/socios/" + SOCIO + "/catalogo")
                            .param("orden", "PRECIO")
                            .with(Sesiones.como(PARTICIPANTE, "BILLETERA_VER")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value(codigo));
        }
    }

    @Test
    @DisplayName("400 AP-VAL-02: un socioId que no es UUID no llega al caso de uso")
    void socioMalFormado() throws Exception {
        mvc.perform(get("/publicidad/socios/no-es-uuid").with(Sesiones.como(PARTICIPANTE, "BILLETERA_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(cu140);
    }

    @Test
    @DisplayName("401: sin sesion ninguna ruta nueva de la tienda responde")
    void sinSesion() throws Exception {
        for (String ruta : RUTAS) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(cu140);
    }

    @Test
    @DisplayName("403: un operador de publicidad no entra por las rutas del participante")
    void otroRol() throws Exception {
        for (String ruta : RUTAS) {
            mvc.perform(get(ruta).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu140);
    }
}
