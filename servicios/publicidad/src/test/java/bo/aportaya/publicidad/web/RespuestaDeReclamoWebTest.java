package bo.aportaya.publicidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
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
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.CU162ResponderReclamo;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.dominio.ReclamoDeCompra;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** CU-162 · el contrato HTTP de la respuesta de quien compro: matriz negativa y forma. La regla, en CU162. */
@PruebaWeb(PublicidadController.class)
class RespuestaDeReclamoWebTest {

    private static final UUID COMPRA = UUID.fromString("d0000000-0000-4000-8000-0000000000c1");
    private static final OffsetDateTime CUANDO = OffsetDateTime.of(2026, 12, 2, 9, 0, 0, 0, ZoneOffset.UTC);
    private static final String RUTA = "/publicidad/compras/" + COMPRA + "/reclamo/respuesta";

    @MockitoBean
    private CU162ResponderReclamo respuestas;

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

    private ResultActions responder(String cuerpo) throws Exception {
        return mvc.perform(post(RUTA)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .content(cuerpo)
                .with(Sesiones.como("PARTICIPANTE")));
    }

    @Test
    @DisplayName("200: el reclamo queda en revision; la persona es la del token")
    void responde() throws Exception {
        when(respuestas.responder(eq(COMPRA), eq("No me la dieron"), any()))
                .thenReturn(new ReclamoDeCompra(
                        COMPRA, CUANDO, CUANDO.plusDays(5), "EN_REVISION", Optional.empty(), Optional.of(CUANDO)));
        responder("{\"motivo\":\"No me la dieron\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_REVISION"))
                .andExpect(jsonPath("$.resultado").doesNotExist())
                .andExpect(jsonPath("$.miRespuestaEn").exists())
                .andExpect(jsonPath("$.motivo").doesNotExist());
        var ctx = ArgumentCaptor.forClass(ContextoSesion.class);
        verify(respuestas).responder(eq(COMPRA), eq("No me la dieron"), ctx.capture());
        assertThat(ctx.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
    }

    @Test
    @DisplayName("404 ajena o sin reclamo; 409 con su codigo")
    void rechazos() throws Exception {
        doThrow(new NoEncontrado()).when(respuestas).responder(eq(COMPRA), eq("ajena"), any());
        mvc.perform(post("/publicidad/compras/" + COMPRA + "/reclamo/respuesta")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .content("{\"motivo\":\"ajena\"}")
                        .with(Sesiones.comoOtro("PARTICIPANTE")))
                .andExpect(status().isNotFound());
        doThrow(new Conflicto(CodigoError.de(162, 12), "Este reclamo ya se resolvio."))
                .when(respuestas)
                .responder(eq(COMPRA), eq("tarde"), any());
        responder("{\"motivo\":\"tarde\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU162-12"));
    }

    @Test
    @DisplayName("400: sin motivo, vacio, de mas de 1000, con campos de mas o sin clave no llega al caso de uso")
    void entradaInvalida() throws Exception {
        for (String cuerpo : new String[] {
            "{}",
            "{\"motivo\":\"\"}",
            "{\"motivo\":\"" + "a".repeat(1001) + "\"}",
            "{\"motivo\":\"x\",\"recibida\":false}"
        }) {
            responder(cuerpo).andExpect(status().isBadRequest());
        }
        mvc.perform(post(RUTA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"x\"}")
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(respuestas);
    }

    @Test
    @DisplayName("401 sin sesion y 403 con otro rol")
    void sinSesionYOtroRol() throws Exception {
        mvc.perform(post(RUTA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .content("{\"motivo\":\"x\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .content("{\"motivo\":\"x\"}")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(respuestas);
    }
}
