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
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.FiltroInvalido;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
 * CORR-C H4 · el contrato HTTP del catalogo de aliados: el precio como CADENA con su moneda,
 * nada del socio que no sea su nombre comercial, el cursor completo o ninguno, y 404 sin contar
 * por que. La matriz negativa la recorre SeguridadWebTest; la consulta, CU138CatalogoDeAliadosTest. Datos SINTETICOS.
 *
 * <p>MKT Ola 1 (CU-140): con un filtro nuevo el pedido va a {@link CU140ExplorarLaTienda} (aca un DOBLE; la
 * validacion real contra la base la prueban CU140TiendaTest y CU140RechazosTest) y cada AP-CU140-0x sale 400.
 */
@PruebaWeb(PublicidadController.class)
class CatalogoDeAliadosWebTest {

    private static final UUID PUBLICACION = UUID.fromString("c0000000-0000-4000-8000-0000000000a1");
    private static final UUID SOCIO = UUID.fromString("c0000000-0000-4000-8000-0000000000b1");
    private static final OffsetDateTime DESDE = OffsetDateTime.of(2026, 12, 1, 12, 0, 0, 0, ZoneOffset.UTC);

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

    private static FilaDelCatalogo fila() {
        return new FilaDelCatalogo(
                PUBLICACION,
                SOCIO,
                "Aliado de demostracion 1",
                "Canasta de prueba",
                Optional.of("Descripcion sintetica"),
                Optional.empty(),
                new BigDecimal("120.5"),
                "BOB",
                3,
                DESDE,
                Optional.empty(),
                Optional.empty(),
                Optional.of(new CategoriaDeLaFila("ALMACEN", "Almacén y abarrotes")),
                new CalificacionAgregada(0, 0, 0, 1, 2),
                false,
                Optional.empty(),
                List.of());
    }

    @Test
    @DisplayName("200: el participante ve el precio como cadena con dos decimales y su moneda, sin datos del socio")
    void listado() throws Exception {
        when(catalogo.pagina(any(), any(), eq(20), any()))
                .thenReturn(new CU138ConsultarCatalogoDeAliados.Pagina(
                        List.of(fila()), Optional.of(DESDE), Optional.of(PUBLICACION), Optional.of("cursor-opaco")));

        String cuerpo = mvc.perform(get("/publicidad/catalogo").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].precio.monto").value("120.50"))
                .andExpect(jsonPath("$.items[0].precio.moneda").value("BOB"))
                .andExpect(jsonPath("$.items[0].aliado.nombre").value("Aliado de demostracion 1"))
                .andExpect(jsonPath("$.items[0].imagenUrl").doesNotExist())
                .andExpect(jsonPath("$.proximoId").value(PUBLICACION.toString()))
                .andExpect(jsonPath("$.proximoCursor").value("cursor-opaco"))
                .andExpect(jsonPath("$.items[0].categoria.codigo").value("ALMACEN"))
                .andExpect(jsonPath("$.items[0].calificacion.promedio").value("4.7"))
                .andExpect(jsonPath("$.items[0].calificacion.cantidad").value(3))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo)
                .doesNotContain("numeroDocumento")
                .doesNotContain("email")
                .doesNotContain("telefono");
    }

    @Test
    @DisplayName("400 AP-VAL-02: cursor a medias, sin tocar la consulta")
    void cursorAMedias() throws Exception {
        mvc.perform(get("/publicidad/catalogo")
                        .param("despuesDeFecha", "2026-12-01T12:00:00Z")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(catalogo);
    }

    @Test
    @DisplayName("400 AP-VAL-02: limite fuera de 1..50")
    void limiteFueraDeRango() throws Exception {
        mvc.perform(get("/publicidad/catalogo")
                        .param("limite", "51")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(catalogo);
    }

    @Test
    @DisplayName("400 AP-VAL-02: una ubicacion con mas de dos decimales; con dos (alrededor de 1 km), 200")
    void ubicacionAproximada() throws Exception {
        for (String[] punto : new String[][] {{"-16.495", "-68.13"}, {"-16.50", "-68.1301"}}) {
            String cuerpo = mvc.perform(get("/publicidad/catalogo")
                            .param("lat", punto[0])
                            .param("lon", punto[1])
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("AP-VAL-02"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertThat(cuerpo).as("no repite donde esta la persona").doesNotContain(punto[0], punto[1]);
        }
        verifyNoInteractions(cu140);

        when(cu140.pagina(any(), any()))
                .thenReturn(new CU138ConsultarCatalogoDeAliados.Pagina(
                        List.of(), Optional.empty(), Optional.empty(), Optional.empty()));
        mvc.perform(get("/publicidad/catalogo")
                        .param("lat", "-16.50")
                        .param("lon", "-68.13")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("200 y 404: el detalle de lo que esta a la venta, y 404 igual para lo que no")
    void detalle() throws Exception {
        when(catalogo.una(eq(PUBLICACION), any())).thenReturn(Optional.of(fila()));
        mvc.perform(get("/publicidad/catalogo/" + PUBLICACION).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Canasta de prueba"))
                .andExpect(jsonPath("$.entregaEstimadaDias").value(3));

        UUID otra = UUID.fromString("c0000000-0000-4000-8000-0000000000a2");
        when(catalogo.una(eq(otra), any())).thenReturn(Optional.empty());
        mvc.perform(get("/publicidad/catalogo/" + otra).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("403: un operador de publicidad no entra por la ruta del participante")
    void otroRol() throws Exception {
        mvc.perform(get("/publicidad/catalogo").with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(catalogo);
    }

    @Test
    @DisplayName("401: sin sesion no se ve el catalogo")
    void sinSesion() throws Exception {
        mvc.perform(get("/publicidad/catalogo")).andExpect(status().isUnauthorized());
        verifyNoInteractions(catalogo);
    }

    @Test
    @DisplayName("CU-140: sin filtros nuevos responde como 1.1.0 por CU-138 y no pasa por CU-140")
    void sinFiltrosNuevosEsLaRutaDe110() throws Exception {
        when(catalogo.pagina(any(), any(), eq(20), any()))
                .thenReturn(new CU138ConsultarCatalogoDeAliados.Pagina(
                        List.of(), Optional.empty(), Optional.empty(), Optional.empty()));
        mvc.perform(get("/publicidad/catalogo")
                        .param("orden", "RECIENTES")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        verifyNoInteractions(cu140);
    }

    @Test
    @DisplayName("CU-140: un filtro nuevo va por CU-140 con todo lo pedido y responde su pagina con proximoCursor")
    void conFiltrosEsCu140() throws Exception {
        when(cu140.pagina(any(), any()))
                .thenReturn(new CU138ConsultarCatalogoDeAliados.Pagina(
                        List.of(fila()), Optional.empty(), Optional.empty(), Optional.of("siguiente")));
        mvc.perform(get("/publicidad/catalogo")
                        .param("q", "cafe")
                        .param("categoria", "ALMACEN")
                        .param("socio", SOCIO.toString())
                        .param("precioMin", "10.00")
                        .param("precioMax", "200.00")
                        .param("entregaMaxDias", "5")
                        .param("calificacionMin", "4")
                        .param("orden", "PRECIO_ASC")
                        .param("limite", "7")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].precio.monto").value("120.50"))
                .andExpect(jsonPath("$.proximoCursor").value("siguiente"))
                .andExpect(jsonPath("$.proximoFecha").doesNotExist());
        var pedido = ArgumentCaptor.forClass(Consulta.class);
        verify(cu140).pagina(pedido.capture(), any());
        var c = pedido.getValue();
        assertThat(c.q()).contains("cafe");
        assertThat(c.categoria()).contains("ALMACEN");
        assertThat(c.socio()).contains(SOCIO);
        assertThat(c.precioMin()).contains("10.00");
        assertThat(c.precioMax()).contains("200.00");
        assertThat(c.entregaMaxDias()).contains(5);
        assertThat(c.calificacionMin()).contains(4);
        assertThat(c.orden()).contains("PRECIO_ASC");
        assertThat(c.limite()).isEqualTo(7);
        verifyNoInteractions(catalogo);
    }

    @Test
    @DisplayName("400 AP-CU140-01..05: cada filtro que CU-140 rechaza sale 400 con su codigo, sin SQL ni la entrada")
    void cadaRechazoDeCu140Es400() throws Exception {
        for (int n = 1; n <= 5; n++) {
            String codigo = "AP-CU140-0" + n;
            doThrow(new FiltroInvalido(new CodigoError(codigo), "Mensaje " + n))
                    .when(cu140)
                    .pagina(any(), any());
            String cuerpo = mvc.perform(get("/publicidad/catalogo")
                            .param("q", "zzz-entrada")
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value(codigo))
                    .andExpect(jsonPath("$.mensaje").value("Mensaje " + n))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertThat(cuerpo).doesNotContain("zzz-entrada").doesNotContainIgnoringCase("select");
        }
    }

    @Test
    @DisplayName("400 AP-VAL-02: el contrato rechaza el precio sin dos decimales y la categoria en minusculas")
    void loQueRechazaElContrato() throws Exception {
        for (String filtro : List.of("precioMin=10.5", "precioMax=abc", "categoria=almacen", "calificacionMin=6")) {
            mvc.perform(get("/publicidad/catalogo?" + filtro).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        }
        verifyNoInteractions(cu140, catalogo);
    }
}
