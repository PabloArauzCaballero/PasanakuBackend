package bo.aportaya.publicidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CORR-C H4 · el contrato HTTP del catalogo de aliados: el precio como CADENA con su moneda,
 * nada del socio que no sea su nombre comercial, el cursor completo o ninguno, y 404 sin contar
 * por que. La matriz negativa generica (sin token 401, sin rol 403) la recorre SeguridadWebTest.
 * Lo que hace la consulta contra la base: CU138CatalogoDeAliadosTest. Datos SINTETICOS.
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
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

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
                Optional.empty());
    }

    @Test
    @DisplayName("200: el participante ve el precio como cadena con dos decimales y su moneda, sin datos del socio")
    void listado() throws Exception {
        when(catalogo.pagina(any(), any(), eq(20), any()))
                .thenReturn(new CU138ConsultarCatalogoDeAliados.Pagina(
                        List.of(fila()), Optional.of(DESDE), Optional.of(PUBLICACION)));

        String cuerpo = mvc.perform(get("/publicidad/catalogo").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].precio.monto").value("120.50"))
                .andExpect(jsonPath("$.items[0].precio.moneda").value("BOB"))
                .andExpect(jsonPath("$.items[0].aliado.nombre").value("Aliado de demostracion 1"))
                .andExpect(jsonPath("$.items[0].imagenUrl").doesNotExist())
                .andExpect(jsonPath("$.proximoId").value(PUBLICACION.toString()))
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

    /**
     * MKT Ola 1 (contrato 1.3.0): mientras el lote L1 no implemente los filtros de CU-140, un
     * pedido que los use responde 501 sin consultar; nunca un catalogo sin filtrar como si lo
     * estuviera. L1 reemplaza esta prueba por las de CU-140.
     */
    @Test
    @DisplayName("501: un filtro de CU-140 todavia sin implementar no devuelve el catalogo sin filtrar")
    void filtroDeLaOla1SinImplementar() throws Exception {
        for (String filtro : List.of("q=cafe", "categoria=ALMACEN", "orden=PRECIO_ASC", "precioMin=1.00", "cursor=x")) {
            mvc.perform(get("/publicidad/catalogo?" + filtro).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isNotImplemented());
        }
        verifyNoInteractions(catalogo);
    }
}
