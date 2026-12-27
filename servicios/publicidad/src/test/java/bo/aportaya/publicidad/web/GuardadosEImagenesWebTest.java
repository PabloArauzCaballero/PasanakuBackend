package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.CompraNoEncontrada;
import bo.aportaya.publicidad.aplicacion.CU167EntregarConCodigo.CodigoEmitido;
import bo.aportaya.publicidad.aplicacion.CU167EntregarConCodigo.CodigoNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU169Guardados;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Pagina;
import bo.aportaya.publicidad.aplicacion.ImagenesDeLaTienda;
import bo.aportaya.publicidad.aplicacion.ImagenesDeLaTienda.Imagen;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import bo.aportaya.publicidad.socios.aplicacion.CU168Sucursales;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio.AlmacenNoDisponible;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio.ArchivoInexistente;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * CU-167, CU-168, CU-169 y las imagenes de CU-147 · el contrato HTTP de lo que sumo la tienda en 3.0.0, con su matriz
 * negativa. Los casos de uso son DOBLES; lo que hacen contra la base esta en sus pruebas de integracion.
 */
@PruebaWeb(PublicidadController.class)
class GuardadosEImagenesWebTest {

    private static final UUID ID = UUID.fromString("c0000000-0000-4000-8000-0000000000f1");
    private static final String GUARDADO = "/publicidad/catalogo/" + ID + "/guardado";
    private static final String CODIGO = "/publicidad/compras/" + ID + "/codigo-de-entrega";
    private static final String SUCURSALES = "/publicidad/socios/" + ID + "/sucursales";
    private static final String IMAGEN = "/publicidad/imagenes/" + ID;
    private static final String CONTENIDO = "/publicidad/piezas-creativas/" + ID + "/contenido";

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
    private PropiedadDeAnunciante propiedad;

    @MockitoBean
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private CU139ComprarAAliado cu139;

    @MockitoBean
    private CU168Sucursales cu168;

    @MockitoBean
    private CU169Guardados cu169;

    @MockitoBean
    private ImagenesDeLaTienda imagenes;

    private static RequestPostProcessor participante() {
        return Sesiones.como("PARTICIPANTE", "BILLETERA_VER");
    }

    @Test
    @DisplayName("código: 201 sin caché; con Idempotency-Key 400 y no se emite; ajena 404; sin configurar 503")
    void codigo() throws Exception {
        when(cu139.emitirCodigo(eq(ID), any()))
                .thenReturn(new CodigoEmitido(
                        ID,
                        "01234567",
                        "APORTAYA:ENTREGA:1:" + ID + ":01234567",
                        OffsetDateTime.of(2026, 12, 25, 12, 10, 0, 0, ZoneOffset.UTC),
                        5))
                .thenThrow(new CompraNoEncontrada())
                .thenThrow(new CodigoNoDisponible());
        mvc.perform(post(CODIGO)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .with(participante()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(cu139);
        mvc.perform(post(CODIGO).with(participante()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.codigo").value("01234567"))
                .andExpect(jsonPath("$.intentos").value(5));
        mvc.perform(post(CODIGO).with(participante())).andExpect(status().isNotFound());
        mvc.perform(post(CODIGO).with(participante()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU167-05"));
    }

    @Test
    @DisplayName("guardados: 204 al guardar y quitar, 404 si no está a la venta, página con cursor nulo al final")
    void guardados() throws Exception {
        mvc.perform(put(GUARDADO).with(participante())).andExpect(status().isNoContent());
        mvc.perform(delete(GUARDADO).with(participante())).andExpect(status().isNoContent());
        doThrow(new NoEncontrado()).when(cu169).guardar(eq(ID), any());
        mvc.perform(put(GUARDADO).with(participante())).andExpect(status().isNotFound());
        when(cu169.listar(any(), any(), any())).thenReturn(new Pagina<>(List.of(), Optional.empty()));
        mvc.perform(get("/publicidad/guardados").with(participante()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.proximoCursor").isEmpty());
        mvc.perform(get("/publicidad/guardados").param("limite", "0").with(participante()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("sucursales de la tienda: un negocio que no se ve es 404")
    void sucursales() throws Exception {
        when(cu168.publicas(eq(ID), any())).thenReturn(Optional.of(List.of())).thenReturn(Optional.empty());
        mvc.perform(get(SUCURSALES).with(participante()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(SUCURSALES).with(participante())).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("imagen de la tienda: sin sesión 200 con el tipo real y sin ejecutar nada; lo no aprobado es 404")
    void imagenPublica() throws Exception {
        when(imagenes.publica(ID))
                .thenReturn(Optional.of(new Imagen(new byte[] {1, 2, 3}, "image/webp")))
                .thenReturn(Optional.empty());
        mvc.perform(get(IMAGEN))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/webp"))
                .andExpect(content().bytes(new byte[] {1, 2, 3}))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                .andExpect(header().string("Cache-Control", "max-age=3600, public"));
        mvc.perform(get("/publicidad/imagenes/" + ID)).andExpect(status().isNotFound());
        mvc.perform(get("/publicidad/imagenes/no-es-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "con el almacén caído la foto es 404 AP-CU147-08 sin caché, nunca 503, aunque el visor pida solo imágenes")
    void fotoSinAlmacen() throws Exception {
        when(imagenes.publica(ID)).thenThrow(new AlmacenNoDisponible("caido", null));
        when(imagenes.deModeracion(eq(ID), any())).thenThrow(new AlmacenNoDisponible("caido", null));
        mvc.perform(get(IMAGEN).accept("image/avif", "image/webp"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.codigo").value("AP-CU147-08"));
        mvc.perform(get(CONTENIDO).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_MODERAR")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU147-08"));
        reset(imagenes);
        when(imagenes.publica(ID)).thenThrow(new ArchivoInexistente(null));
        mvc.perform(get(IMAGEN))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.codigo").value("AP-CU147-08"));
    }

    @Test
    @DisplayName(
            "un pedido que no acepta imágenes, o con un Accept que no se entiende, es 406 del contrato y nunca 500")
    void formatoQueNoSeAcepta() throws Exception {
        when(imagenes.publica(ID)).thenReturn(Optional.of(new Imagen(new byte[] {1, 2, 3}, "image/png")));
        for (String acepta : new String[] {"application/json", "text/html", "///", "image/png;q=x"}) {
            mvc.perform(get(IMAGEN).header("Accept", acepta))
                    .andExpect(status().isNotAcceptable())
                    .andExpect(content().contentType("application/json"))
                    .andExpect(jsonPath("$.codigo").value("AP-VAL-04"));
        }
    }

    @Test
    @DisplayName("contenido de una pieza: solo quien modera, y no queda en cachés")
    void contenidoParaModerar() throws Exception {
        when(imagenes.deModeracion(eq(ID), any())).thenReturn(Optional.of(new Imagen(new byte[] {1}, "image/png")));
        mvc.perform(get(CONTENIDO).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_MODERAR")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(CONTENIDO).with(participante())).andExpect(status().isForbidden());
        mvc.perform(get("/publicidad/piezas-creativas/" + ID + "/contenido")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("matriz negativa: sin sesión 401 y sin rol de participante 403 en cada ruta nueva")
    void negativos() throws Exception {
        for (var ruta : List.<java.util.function.Supplier<MockHttpServletRequestBuilder>>of(
                () -> post("/publicidad/compras/" + ID + "/codigo-de-entrega"),
                () -> put("/publicidad/catalogo/" + ID + "/guardado"),
                () -> delete("/publicidad/catalogo/" + ID + "/guardado"),
                () -> get("/publicidad/guardados"),
                () -> get("/publicidad/socios/" + ID + "/sucursales"))) {
            mvc.perform(ruta.get()).andExpect(status().isUnauthorized());
            mvc.perform(ruta.get().with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu139, cu168, cu169);
    }
}
