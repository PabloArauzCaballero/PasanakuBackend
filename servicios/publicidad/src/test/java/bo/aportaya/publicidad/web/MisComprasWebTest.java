package bo.aportaya.publicidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.ContextoSesion;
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
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenasConResumen;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio.SugerenciaVista;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.CompraPropia;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.CursorInvalido;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Pagina;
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
import org.springframework.test.web.servlet.ResultActions;

/**
 * MKT Ola 1 · L2 · el contrato HTTP de los LISTADOS del lote: «Mis compras» ({@code listarMisCompras}, H1.S4.M6), las
 * resenas con su resumen (H1.S4.M5) y las sugerencias (CU-142). La matriz 401/403 de las nueve rutas vive en
 * {@link ResenasYSugerenciasWebTest}. «Mis compras» y su matriz negativa: sin
 * token 401, otro rol 403, la identidad sale del TOKEN (no hay parametro de usuario que cambiar), el monto como cadena,
 * sin billetera ni retencion, y el cursor ajeno 400. Lo que hace contra la base: CU141Test. Datos SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class MisComprasWebTest {

    private static final UUID COMPRA = UUID.fromString("d0000000-0000-4000-8000-0000000000c1");
    private static final UUID PUBLICACION = UUID.fromString("d0000000-0000-4000-8000-0000000000a1");
    private static final UUID SOCIO = UUID.fromString("d0000000-0000-4000-8000-0000000000b1");
    private static final UUID RESENA = UUID.fromString("d0000000-0000-4000-8000-0000000000e1");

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
    private ConsultarMisCompras misCompras;

    @MockitoBean
    private CU141CalificarCompra cu141;

    @MockitoBean
    private CU142SugerirAlSocio cu142;

    private static final UUID ID = UUID.fromString("d0000000-0000-4000-8000-0000000000f1");
    private static final OffsetDateTime CUANDO = OffsetDateTime.of(2026, 12, 2, 9, 0, 0, 0, ZoneOffset.UTC);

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

    private ResultActions leer(String ruta) throws Exception {
        return mvc.perform(get(ruta).with(Sesiones.como("PARTICIPANTE")));
    }

    private static CompraPropia compra(boolean puedeCalificar, Optional<UUID> resena) {
        return new CompraPropia(
                COMPRA,
                PUBLICACION,
                SOCIO,
                "Café de Prueba S.R.L.",
                Optional.empty(),
                "Café en grano 500 g",
                Optional.of("https://cdn.ejemplo.bo/cafe.webp"),
                new BigDecimal("120"),
                "BOB",
                "PAGADA",
                OffsetDateTime.of(2026, 12, 1, 12, 0, 0, 0, ZoneOffset.UTC),
                puedeCalificar,
                resena,
                Optional.empty(),
                Optional.empty(),
                false,
                Optional.empty(),
                Optional.of(OffsetDateTime.of(2026, 12, 20, 10, 0, 0, 0, ZoneOffset.UTC)),
                puedeCalificar ? Optional.of("ALMACEN") : Optional.empty(),
                Optional.empty());
    }

    @Test
    @DisplayName(
            "200: mis compras con monto como cadena, socio público, puedeCalificar y cursor; sin billetera ni retención")
    void listar() throws Exception {
        when(misCompras.listar(eq(20), isNull(), any()))
                .thenReturn(new Pagina<>(
                        List.of(compra(true, Optional.empty()), compra(false, Optional.of(RESENA))),
                        Optional.of("Y3Vyc29y")));
        mvc.perform(get("/publicidad/compras/mias").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].compraId").value(COMPRA.toString()))
                .andExpect(jsonPath("$.items[0].monto.monto").value("120.00"))
                .andExpect(jsonPath("$.items[0].monto.moneda").value("BOB"))
                .andExpect(jsonPath("$.items[0].categoriaCodigo").value("ALMACEN"))
                .andExpect(jsonPath("$.items[1].categoriaCodigo").doesNotExist())
                .andExpect(jsonPath("$.items[0].socio.nombre").value("Café de Prueba S.R.L."))
                .andExpect(jsonPath("$.items[0].puedeCalificar").value(true))
                .andExpect(jsonPath("$.items[1].resenaId").value(RESENA.toString()))
                .andExpect(jsonPath("$.items[0].cuentaBilleteraId").doesNotExist())
                .andExpect(jsonPath("$.items[0].retencionId").doesNotExist())
                .andExpect(jsonPath("$.items[0].compradaPor").doesNotExist())
                .andExpect(jsonPath("$.proximoCursor").value("Y3Vyc29y"));
    }

    @Test
    @DisplayName("200: la persona es la del token; el límite y el cursor llegan al caso de uso tal cual")
    void laIdentidadSaleDelToken() throws Exception {
        when(misCompras.listar(eq(5), eq("abc"), any())).thenReturn(new Pagina<>(List.of(), Optional.empty()));
        mvc.perform(get("/publicidad/compras/mias")
                        .param("limite", "5")
                        .param("cursor", "abc")
                        .with(Sesiones.comoOtro("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        var ctx = ArgumentCaptor.forClass(ContextoSesion.class);
        verify(misCompras).listar(eq(5), eq("abc"), ctx.capture());
        assertThat(ctx.getValue().usuarioId()).isEqualTo(Sesiones.OTRO_USUARIO);
    }

    @Test
    @DisplayName("400 AP-CU140-05: un cursor que no es de esta lista")
    void cursorInvalido() throws Exception {
        when(misCompras.listar(any(), eq("ajeno"), any())).thenThrow(new CursorInvalido());
        mvc.perform(get("/publicidad/compras/mias").param("cursor", "ajeno").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-CU140-05"));
    }

    @Test
    @DisplayName("400: límite fuera de 1..50 no llega al caso de uso")
    void limiteFueraDeRango() throws Exception {
        for (String limite : List.of("0", "51", "uno")) {
            mvc.perform(get("/publicidad/compras/mias").param("limite", limite).with(Sesiones.como("PARTICIPANTE")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(misCompras);
    }

    @Test
    @DisplayName("401 sin sesión y 403 con otro rol: no se consulta nada")
    void sinSesionYOtroRol() throws Exception {
        mvc.perform(get("/publicidad/compras/mias")).andExpect(status().isUnauthorized());
        mvc.perform(get("/publicidad/compras/mias")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(misCompras);
    }

    @Test
    @DisplayName(
            "200 las reseñas de publicación y socio con su resumen (promedio como cadena, distribución); 404; 400 cursor")
    void listarResenas() throws Exception {
        var pagina = new ResenasConResumen(
                new Pagina<>(List.of(resena(Optional.empty())), Optional.of("c2lndWU")),
                new CalificacionAgregada(0, 0, 1, 0, 1));
        when(cu141.deLaPublicacion(eq(ID), eq(20), isNull(), any())).thenReturn(pagina);
        when(cu141.delSocio(eq(ID), eq(10), isNull(), any())).thenReturn(pagina);
        leer("/publicidad/catalogo/" + ID + "/resenas")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumen.promedio").value("4.0"))
                .andExpect(jsonPath("$.resumen.cantidad").value(2))
                .andExpect(jsonPath("$.resumen.distribucion.3").value(1))
                .andExpect(jsonPath("$.resumen.distribucion.5").value(1))
                .andExpect(jsonPath("$.proximoCursor").value("c2lndWU"));
        leer("/publicidad/socios/" + ID + "/resenas?limite=10").andExpect(status().isOk());
        doThrow(new NoEncontrado()).when(cu141).delSocio(eq(ID), eq(20), isNull(), any());
        leer("/publicidad/socios/" + ID + "/resenas").andExpect(status().isNotFound());
        doThrow(new CursorInvalido()).when(cu141).deLaPublicacion(eq(ID), eq(20), eq("x"), any());
        leer("/publicidad/catalogo/" + ID + "/resenas?cursor=x")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-CU140-05"));
    }

    @Test
    @DisplayName("200 las sugerencias del socio y las propias; 404 a quien no representa al socio")
    void listarSugerencias() throws Exception {
        var pagina = new Pagina<>(List.of(sugerencia()), Optional.<String>empty());
        when(cu142.delSocio(eq(ID), eq(20), isNull(), any())).thenReturn(pagina);
        when(cu142.mias(eq(20), isNull(), any())).thenReturn(pagina);
        leer("/publicidad/socios/" + ID + "/sugerencias")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].tipo").value("PRODUCTO"));
        leer("/publicidad/sugerencias/mias")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].estrellas").value(5));
        doThrow(new NoEncontrado()).when(cu142).delSocio(eq(ID), eq(3), isNull(), any());
        leer("/publicidad/socios/" + ID + "/sugerencias?limite=3").andExpect(status().isNotFound());
    }

    @Test
    @DisplayName(
            "200 marcarSugerenciasLeidas con cuántas cambiaron; 404 a quien no representa; 400 lista vacía o de más de 50")
    void marcarLeidas() throws Exception {
        String ruta = "/publicidad/socios/" + ID + "/sugerencias/leidas";
        when(cu142.marcarLeidas(eq(ID), eq(List.of(ID)), any())).thenReturn(1);
        marcar(ruta, "[\"" + ID + "\"]")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marcadas").value(1));
        doThrow(new NoEncontrado()).when(cu142).marcarLeidas(eq(ID), eq(List.of(ID)), any());
        marcar(ruta, "[\"" + ID + "\"]").andExpect(status().isNotFound());
        for (String lista : List.of("[]", "[\"no-es-uuid\"]", "[" + cincuentaYUno() + "]")) {
            marcar(ruta, lista).andExpect(status().isBadRequest());
        }
    }

    private ResultActions marcar(String ruta, String lista) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(ruta)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"sugerenciaIds\":" + lista + "}")
                .with(Sesiones.como("PARTICIPANTE")));
    }

    private static String cincuentaYUno() {
        var ids = new java.util.ArrayList<String>();
        for (int i = 0; i < 51; i++) {
            ids.add("\"" + UUID.randomUUID() + "\"");
        }
        return String.join(",", ids);
    }
}
