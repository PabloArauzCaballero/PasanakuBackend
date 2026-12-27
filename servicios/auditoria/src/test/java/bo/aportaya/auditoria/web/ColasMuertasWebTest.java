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
class ColasMuertasWebTest {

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

    private MockHttpServletRequestBuilder reprocesar(String motivo) {
        return post("/plataforma/colas-muertas/{t}/reprocesos", TOPICO)
                .header("Idempotency-Key", "a0000000-0000-4000-8000-0000000000c1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"" + motivo + "\"}");
    }

    @Test
    @DisplayName("correcto · ver con el tablero y reprocesar con incidentes; el motivo llega en palabras")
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
                                LectorDeColasMuertas.Situacion.PENDIENTE))));
        when(cu191.reprocesar(any(), any(), any())).thenReturn(new CU191AtenderColasMuertas.Reprocesado(1, 0));
        mvc.perform(get("/plataforma/colas-muertas").with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensajes[0].motivo").value("Un sistema del que depende no respondió a tiempo."))
                .andExpect(jsonPath("$.mensajes[0].causa").doesNotExist());
        mvc.perform(reprocesar("se levanto el servicio").with(Sesiones.como("SYSTEMS_ADMIN", "INCIDENTE_GESTIONAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.republicados").value(1));
    }

    @Test
    @DisplayName("invalido · sin sesion 401, con otro permiso 403, y mirar no alcanza para reprocesar")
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
    @DisplayName("limite · sin un motivo que diga algo, 400 sin llegar al caso de uso")
    void sinMotivo() throws Exception {
        mvc.perform(reprocesar("porque si").with(Sesiones.como("SYSTEMS_ADMIN", "INCIDENTE_GESTIONAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu191);
    }
}
