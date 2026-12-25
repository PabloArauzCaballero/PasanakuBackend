package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-143 (E7) · quien ve las coincidencias de un negocio y quien solo mira su ficha: el contrato HTTP y su matriz negativa.
 * Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class CoincidenciasDeSocioWebTest {

    private static final UUID SOCIO = ExpedienteDeSocioWebTest.SOCIO;
    private static final String OPERADOR = ExpedienteDeSocioWebTest.OPERADOR;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ExpedientesDeSocio expedientes;

    @MockitoBean
    private bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio coincidencias;

    @MockitoBean
    private bo.aportaya.publicidad.socios.aplicacion.PosiblesVinculos vinculos;

    @Test
    @DisplayName(
            "posibles vínculos: los ven y resuelven el oficial y el supervisor; el resto 403, sin sesión 401, motivo corto 400, sin el documento entero")
    void posiblesVinculos() throws Exception {
        UUID caso = UUID.randomUUID();
        var vista = new bo.aportaya.publicidad.socios.aplicacion.PosiblesVinculos.Vista(
                new bo.aportaya.publicidad.socios.dominio.PosibleVinculo(
                        caso,
                        SOCIO,
                        "Comercio de prueba",
                        UUID.randomUUID(),
                        "Persona Duena",
                        "1000001",
                        bo.aportaya.publicidad.socios.dominio.NombreDePersona.Parecido.IGUAL,
                        bo.aportaya.publicidad.socios.dominio.PosibleVinculo.Estado.ABIERTO,
                        null,
                        false,
                        java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC)),
                "Persona Duena",
                false);
        when(vinculos.listar(any(), any(), any()))
                .thenReturn(new bo.aportaya.publicidad.socios.aplicacion.PosiblesVinculos.Pagina(
                        List.of(vista), java.util.Optional.empty()));
        when(vinculos.resolver(any(), any(), any(), any())).thenReturn(vista);
        String cuerpo = "{\"decision\":\"OTRA_PERSONA\",\"motivo\":\"Comparada la cedula\"}";
        for (String rol : List.of("OFICIAL_CUMPLIMIENTO", "SUPERVISOR_CUMPLIMIENTO")) {
            mvc.perform(get("/socios/posibles-vinculos").with(Sesiones.como(rol)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].documentoEnmascarado").value("***001"))
                    .andExpect(jsonPath("$.items[0].parecido").value("IGUAL"));
            mvc.perform(conCuerpo(post("/socios/posibles-vinculos/{vinculoId}/resolucion", caso), cuerpo)
                            .with(Sesiones.como(rol)))
                    .andExpect(status().isOk());
        }
        var comercial = Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES");
        mvc.perform(get("/socios/posibles-vinculos").with(comercial)).andExpect(status().isForbidden());
        mvc.perform(conCuerpo(post("/socios/posibles-vinculos/{vinculoId}/resolucion", caso), cuerpo)
                        .with(comercial))
                .andExpect(status().isForbidden());
        mvc.perform(get("/socios/posibles-vinculos")).andExpect(status().isUnauthorized());
        mvc.perform(conCuerpo(post("/socios/posibles-vinculos/{vinculoId}/resolucion", caso), cuerpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(conCuerpo(
                                post("/socios/posibles-vinculos/{vinculoId}/resolucion", caso),
                                "{\"decision\":\"OTRA_PERSONA\",\"motivo\":\"no\"}")
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "freno: lo lee solo nucleo-financiero, sin el motivo; el resto 403, sin sesión 401, negocio inexistente 404")
    void freno() throws Exception {
        when(coincidencias.freno(any(), any())).thenReturn(new bo.aportaya.publicidad.socios.dominio.Freno(true, 3));
        var nucleo = Sesiones.como("SERVICIO_NUCLEO_FINANCIERO", "SERVICIO_NUCLEO_FINANCIERO");
        mvc.perform(get("/socios/interno/{socioId}/freno", SOCIO).with(nucleo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$.frenado").value(true))
                .andExpect(jsonPath("$.version").value(3));
        for (String otro : List.of("OFICIAL_CUMPLIMIENTO", "SERVICIO_CUMPLIMIENTO", "PORTAL_SOCIO")) {
            mvc.perform(get("/socios/interno/{socioId}/freno", SOCIO).with(Sesiones.como(otro, otro)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/socios/interno/{socioId}/freno", SOCIO)).andExpect(status().isUnauthorized());
        when(coincidencias.freno(any(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/interno/{socioId}/freno", SOCIO).with(nucleo)).andExpect(status().isNotFound());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder conCuerpo(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName(
            "coincidencias: la bandeja es del oficial y la participación de cumplimiento; el resto 403, sin sesión 401, y el oficial mira la ficha sin poder cambiarla")
    void coincidencias() throws Exception {
        UUID cribado = UUID.randomUUID();
        when(coincidencias.listar(org.mockito.ArgumentMatchers.anyBoolean(), any(), any(), any()))
                .thenReturn(new bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio.Pagina(
                        List.of(new bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio(
                                cribado,
                                SOCIO,
                                "Comercio de prueba",
                                false,
                                "Persona Duena",
                                "1000001",
                                false,
                                false,
                                true,
                                false,
                                false,
                                true,
                                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC))),
                        java.util.Optional.empty()));
        when(coincidencias.intervino(any(), any(), any())).thenReturn(true);
        var oficial = Sesiones.como("OFICIAL_CUMPLIMIENTO");
        var comercial = Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES");
        String interna = "/socios/interno/" + SOCIO + "/participacion/" + UUID.randomUUID();
        mvc.perform(get("/socios/coincidencias").with(oficial))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].sobre").value("BENEFICIARIO"))
                .andExpect(jsonPath("$.items[0].estado").value("ESPERA_DATOS"))
                .andExpect(jsonPath("$.items[0].documentoEnmascarado").value("***001"));
        mvc.perform(get(interna).with(Sesiones.como("SERVICIO_CUMPLIMIENTO", "SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intervino").value(true));
        mvc.perform(get("/socios/coincidencias").with(comercial)).andExpect(status().isForbidden());
        mvc.perform(get(interna).with(oficial)).andExpect(status().isForbidden());
        mvc.perform(get(interna).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/socios/coincidencias")).andExpect(status().isUnauthorized());
        when(coincidencias.ver(any(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/coincidencias/" + cribado).with(oficial)).andExpect(status().isNotFound());
        mvc.perform(get("/socios/coincidencias/" + cribado).with(comercial)).andExpect(status().isForbidden());
        mvc.perform(get("/socios/coincidencias/" + cribado)).andExpect(status().isUnauthorized());
        when(expedientes.consultar(any(), any(), any())).thenReturn(VistaDeExpediente.vista());
        mvc.perform(get("/socios/expedientes/" + SOCIO).with(oficial)).andExpect(status().isOk());
        mvc.perform(post("/socios/expedientes/" + SOCIO + "/decision")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APROBAR\",\"version\":3}")
                        .with(oficial))
                .andExpect(status().isForbidden());
    }
}
