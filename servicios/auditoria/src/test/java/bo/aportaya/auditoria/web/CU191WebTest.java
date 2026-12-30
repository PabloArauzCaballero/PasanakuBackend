package bo.aportaya.auditoria.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.auditoria.aplicacion.CU190AtenderErroresDeClientes;
import bo.aportaya.auditoria.aplicacion.CU191AtenderColasMuertas;
import bo.aportaya.auditoria.aplicacion.ConsultarOperacionDePlataforma;
import bo.aportaya.auditoria.aplicacion.RegistrarOperacionDePlataforma;
import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-191 por HTTP: quien ve la bandeja, quien reprocesa y que se rechaza. */
@PruebaWeb(PlataformaController.class)
class CU191WebTest {

    private static final String TOPICO = "aportaya.aportes.periodo_recaudado";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrarOperacionDePlataforma registrar;

    @MockitoBean
    private ConsultarOperacionDePlataforma consultar;

    @MockitoBean
    private CU159GestionarIncidente cu159;

    @MockitoBean
    private CU189RegistrarErrorDeCliente cu189;

    @MockitoBean
    private CU190AtenderErroresDeClientes cu190;

    @MockitoBean
    private CU191AtenderColasMuertas cu191;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU191ListarEnviosFallidos enviosFallidos;

    private MockHttpServletRequestBuilder reprocesar(String motivo) {
        return post("/plataforma/colas-muertas/{t}/reprocesos", TOPICO)
                .header("Idempotency-Key", "a0000000-0000-4000-8000-0000000000c1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"" + motivo + "\"}");
    }

    @Test
    @DisplayName(
            "Dado un mensaje en la cola muerta · Cuando se lista la bandeja · Entonces aparece con su motivo en palabras y sin su contenido")
    void atiende() throws Exception {
        when(cu191.listar())
                .thenReturn(new CU191AtenderColasMuertas.Bandeja(
                        true,
                        List.of(new LectorDeColasMuertas.MensajeMuerto(
                                TOPICO,
                                0,
                                7,
                                null,
                                "java.net.SocketTimeoutException",
                                Instant.parse("2026-12-27T10:00:00Z"),
                                0,
                                LectorDeColasMuertas.Situacion.PENDIENTE)),
                        true,
                        100));
        when(cu191.reprocesar(any(), any(), any())).thenReturn(new CU191AtenderColasMuertas.Reprocesado(1, 0));
        mvc.perform(get("/plataforma/colas-muertas").with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensajes[0].motivo").value("Un sistema del que depende no respondió a tiempo."))
                .andExpect(jsonPath("$.mensajes[0].causa").doesNotExist())
                .andExpect(jsonPath("$.recortada").value(true))
                .andExpect(jsonPath("$.ultimosPorParticion").value(100));
        mvc.perform(reprocesar("se levanto el servicio").with(Sesiones.como("SYSTEMS_ADMIN", "INCIDENTE_GESTIONAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.republicados").value(1));
    }

    @Test
    @DisplayName("Dado alguien que solo puede mirar · Cuando pide reprocesar · Entonces responde 403")
    void matrizNegativa() throws Exception {
        mvc.perform(get("/plataforma/colas-muertas")).andExpect(status().isUnauthorized());
        mvc.perform(reprocesar("se levanto el servicio")).andExpect(status().isUnauthorized());
        mvc.perform(get("/plataforma/colas-muertas").with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(reprocesar("se levanto el servicio")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/plataforma/colas-muertas/{topico}/reprocesos", TOPICO)
                        .header("Idempotency-Key", "a0000000-0000-4000-8000-0000000000c2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"no me corresponde\"}")
                        .with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu191);
    }

    @Test
    @DisplayName("Dado un motivo de menos de diez caracteres · Cuando se pide reprocesar · Entonces responde 400")
    void sinMotivo() throws Exception {
        mvc.perform(reprocesar("porque si").with(Sesiones.como("SYSTEMS_ADMIN", "INCIDENTE_GESTIONAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu191);
    }

    @Test
    @DisplayName(
            "Dado un envío que no salió · Cuando se lista · Entonces sale sin contenido, y sin el permiso no se ve")
    void enviosFallidos() throws Exception {
        var envio = new bo.aportaya.auditoria.dominio.EnvioFallido(
                "aportes",
                java.util.UUID.fromString("a0000000-0000-4000-8000-0000000000e1"),
                "aportes.pago",
                true,
                5,
                java.time.OffsetDateTime.parse("2026-12-27T10:00:00Z"),
                null,
                "No quedó anotado por qué falló.");
        when(enviosFallidos.pagina(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any()))
                .thenReturn(
                        new bo.aportaya.auditoria.aplicacion.CU191ListarEnviosFallidos.Pagina(List.of(envio), false));

        mvc.perform(get("/plataforma/envios-fallidos").with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.envios[0].servicio").value("aportes"))
                .andExpect(jsonPath("$.envios[0].payload").doesNotExist())
                .andExpect(jsonPath("$.envios[0].ultimoError").doesNotExist());
        mvc.perform(get("/plataforma/envios-fallidos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/plataforma/envios-fallidos").with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/plataforma/envios-fallidos?limite=1000")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isBadRequest());
    }
}
