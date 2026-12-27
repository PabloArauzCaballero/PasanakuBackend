package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.CompraNoEncontrada;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CORR-C H5 · el contrato HTTP de la compra (CU-139) y su matriz de autorizacion negativa (regla 80.2.3): sin token 401,
 * rol insuficiente 403, la compra ajena 404 (el caso de uso decide BOLA y la web no cuenta si existe), la billetera
 * caida 503, el precio como cadena y sin la billetera ni la retencion en la respuesta. Lo que hace contra la base:
 * CU139CompraAAliadoTest. Datos SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class CompraAAliadoWebTest {

    private static final UUID COMPRA = UUID.fromString("c0000000-0000-4000-8000-0000000000c1");
    private static final UUID PUBLICACION = UUID.fromString("c0000000-0000-4000-8000-0000000000a1");
    private static final UUID BILLETERA = UUID.fromString("c0000000-0000-4000-8000-0000000000d1");
    private static final String CLAVE = "c0000000-0000-4000-8000-0000000000e1";
    private static final String CUERPO = "{\"publicacionId\":\"" + PUBLICACION + "\",\"cuentaBilleteraId\":\""
            + BILLETERA + "\",\"montoEsperado\":{\"monto\":\"120.00\",\"moneda\":\"BOB\"}}";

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
    private CU139ComprarAAliado cu139;

    private static Vista vista(String estado) {
        return new Vista(
                COMPRA,
                PUBLICACION,
                estado,
                new BigDecimal("120"),
                "BOB",
                Optional.of(OffsetDateTime.of(2026, 12, 11, 12, 0, 0, 0, ZoneOffset.UTC)),
                Optional.empty());
    }

    @Test
    @DisplayName(
            "201: compra RETENIDA, precio como cadena con dos decimales, sin billetera ni retención en la respuesta")
    void comprar() throws Exception {
        when(cu139.comprar(any(), eq(CLAVE), any())).thenReturn(vista("RETENIDA"));
        mvc.perform(post("/publicidad/compras")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.compraId").value(COMPRA.toString()))
                .andExpect(jsonPath("$.estado").value("RETENIDA"))
                .andExpect(jsonPath("$.monto.monto").value("120.00"))
                .andExpect(jsonPath("$.cuentaBilleteraId").doesNotExist())
                .andExpect(jsonPath("$.retencionId").doesNotExist());
    }

    @Test
    @DisplayName("400: sin Idempotency-Key no se compra")
    void sinClave() throws Exception {
        mvc.perform(post("/publicidad/compras")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu139);
    }

    @Test
    @DisplayName("400: un campo no declarado en el cuerpo se rechaza (lista blanca, mass assignment)")
    void campoExtra() throws Exception {
        mvc.perform(post("/publicidad/compras")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("}}", "},\"precioFinal\":\"1.00\"}"))
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu139);
    }

    @Test
    @DisplayName("422 AP-CU139-04: saldo insuficiente es una regla del negocio, no un 500")
    void saldoInsuficiente() throws Exception {
        when(cu139.comprar(any(), anyString(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(139, 4), "No te alcanza el saldo."));
        mvc.perform(post("/publicidad/compras")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU139-04"));
    }

    @Test
    @DisplayName("503 AP-CU139-09: la billetera no respondió; reintentar con la misma clave retoma")
    void billeteraCaida() throws Exception {
        when(cu139.comprar(any(), anyString(), any())).thenThrow(new BilleteraNoDisponible());
        mvc.perform(post("/publicidad/compras")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU139-09"));
    }

    @Test
    @DisplayName("200 / 404: el aliado confirma la entrega; quien no lo representa recibe 404 sin saber si existe")
    void confirmarEntrega() throws Exception {
        when(cu139.confirmarEntrega(eq(COMPRA), eq("12345678"), eq(CLAVE), any()))
                .thenReturn(vista("PAGADA"));
        mvc.perform(post("/publicidad/compras/" + COMPRA + "/entrega")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"12345678\"}")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PAGADA"));

        UUID ajena = UUID.fromString("c0000000-0000-4000-8000-0000000000c2");
        when(cu139.confirmarEntrega(eq(ajena), any(), anyString(), any())).thenThrow(new CompraNoEncontrada());
        mvc.perform(post("/publicidad/compras/" + ajena + "/entrega")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"12345678\"}")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("200 / 404: el comprador cancela; otra persona recibe 404")
    void cancelar() throws Exception {
        when(cu139.cancelar(eq(COMPRA), eq(CLAVE), any())).thenReturn(vista("LIBERADA"));
        mvc.perform(post("/publicidad/compras/" + COMPRA + "/cancelacion")
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("LIBERADA"));

        UUID ajena = UUID.fromString("c0000000-0000-4000-8000-0000000000c3");
        when(cu139.cancelar(eq(ajena), anyString(), any())).thenThrow(new CompraNoEncontrada());
        mvc.perform(post("/publicidad/compras/" + ajena + "/cancelacion")
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("403: un operador de publicidad no compra, no confirma ni cancela por estas rutas")
    void rolInsuficiente() throws Exception {
        var operador = Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES");
        mvc.perform(post("/publicidad/compras")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO)
                        .with(operador))
                .andExpect(status().isForbidden());
        mvc.perform(post("/publicidad/compras/" + COMPRA + "/entrega")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"12345678\"}")
                        .with(operador))
                .andExpect(status().isForbidden());
        mvc.perform(post("/publicidad/compras/" + COMPRA + "/cancelacion")
                        .header("Idempotency-Key", CLAVE)
                        .with(operador))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu139);
    }

    @Test
    @DisplayName("401: sin sesión no se compra, no se confirma ni se cancela")
    void sinSesion() throws Exception {
        mvc.perform(post("/publicidad/compras")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/publicidad/compras/" + COMPRA + "/entrega").header("Idempotency-Key", CLAVE))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/publicidad/compras/" + COMPRA + "/cancelacion").header("Idempotency-Key", CLAVE))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu139);
    }
}
