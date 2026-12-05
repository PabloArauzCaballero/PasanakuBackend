package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-153 · el contrato HTTP de las rutas de tiempo real (lote L2): forma de la respuesta y matriz negativa (sin
 * sesion, sin permiso, sin sesion_id, limite). Los casos de uso son dobles: lo que hacen se prueba en
 * {@code tiempo_real/CU153*Test} contra PostgreSQL real.
 */
@PruebaWeb(ConversacionesController.class)
class TiempoRealWebTest {

    private static final String BOLETOS = "/conversaciones/tiempo-real/boletos";
    private static final UUID SESION = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final String BOLETO = "q0XbM1n7pV4cR2sT8uW6yZ0aB3dE5fG7hJ9kL1mN3pQ";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU153EmitirBoleto cu153Boleto;

    @Test
    @DisplayName("Escenario: emitir un boleto — 201 con boleto, vencimiento, ruta por Kong y subprotocolo")
    void emitirBoletoDevuelveLaFormaDelContrato() throws Exception {
        when(cu153Boleto.emitir(any(), eq(SESION)))
                .thenReturn(new CU153EmitirBoleto.BoletoEmitido(BOLETO, OffsetDateTime.parse("2026-12-05T14:33:00Z")));

        mvc.perform(post(BOLETOS).with(Sesiones.enSesion(Sesiones.USUARIO, SESION, "PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.boleto").value(BOLETO))
                .andExpect(jsonPath("$.ruta").value("/api/v1/conversaciones/tiempo-real"))
                .andExpect(jsonPath("$.subprotocolo").value("aportaya.chat.v1"))
                .andExpect(jsonPath("$.venceEn").exists());
    }

    @Test
    @DisplayName("401: sin sesion no se emite boleto")
    void sinSesionNoHayBoleto() throws Exception {
        mvc.perform(post(BOLETOS)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu153Boleto);
    }

    @Test
    @DisplayName("403: sin el permiso de participante no se emite boleto")
    void sinPermisoNoHayBoleto() throws Exception {
        mvc.perform(post(BOLETOS).with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        verifyNoInteractions(cu153Boleto);
    }

    @Test
    @DisplayName("401: un token sin sesion_id no canjea boleto (no habria sesion que revocar)")
    void sinSesionIdNoHayBoleto() throws Exception {
        mvc.perform(post(BOLETOS).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu153Boleto);
    }

    @Test
    @DisplayName("429: una app que reconecta en bucle choca con el tope de boletos por minuto")
    void topeDeBoletos() throws Exception {
        when(cu153Boleto.emitir(any(), eq(SESION))).thenThrow(new LimiteDeUsoExcedido(Duration.ofMinutes(1)));

        mvc.perform(post(BOLETOS).with(Sesiones.enSesion(Sesiones.USUARIO, SESION, "PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }
}
