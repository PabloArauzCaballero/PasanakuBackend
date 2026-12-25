package bo.aportaya.aportes.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarExcepcionesDelGrupo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * F4.L5.M52 · la mitad PRODUCTORA del pacto {@code contratos/pactos/transparencia-aportes-excepciones-del-grupo.json}: el
 * controlador REAL, con la lectura doblada, responde EXACTAMENTE el ejemplo del pacto. Tres niveles: correcto (dos
 * abiertas); limite (cero abiertas es 200 con 0, no 404); invalido (otra identidad de servicio, una persona o sin token
 * no llegan a la lectura; un grupo que no es UUID o falta una fecha es 400).
 */
@PruebaWeb(AportesController.class)
class ExcepcionesDelGrupoPactoWebTest {

    private static final String PACTO = "contratos/pactos/transparencia-aportes-excepciones-del-grupo.json";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo generarObligaciones;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.HechosDeGrupos grupos;

    @MockitoBean
    private ConsultarRecaudoDiario recaudosDiarios;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota primeraCuota;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada conSaldo;

    @MockitoBean
    private ConsultarExcepcionesDelGrupo excepciones;

    private JsonNode pacto;

    @BeforeEach
    void leer() throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        pacto = json.readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private JsonNode interaccion(String id) {
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    private ResultActions pedir(JsonNode i, String rol) throws Exception {
        return mvc.perform(get(i.at("/peticion/ruta").asText())
                .param("desde", i.at("/peticion/consulta/desde").asText())
                .param("hasta", i.at("/peticion/consulta/hasta").asText())
                .with(Sesiones.como(rol)));
    }

    private void responde(String id, int abiertas) throws Exception {
        JsonNode i = interaccion(id);
        UUID grupo = UUID.fromString(i.at("/respuesta/ejemplo/grupoId").asText());
        when(excepciones.abiertas(eq(grupo), any(), any(), any())).thenReturn(abiertas);
        String cuerpo = pedir(i, "SERVICIO_TRANSPARENCIA")
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · correcto: dos excepciones abiertas, aportes responde exactamente el ejemplo")
    void conExcepciones() throws Exception {
        responde("con-excepciones", 2);
    }

    @Test
    @DisplayName("pacto · limite: sin excepciones abiertas es 200 con abiertas=0, no 404")
    void sinExcepciones() throws Exception {
        responde("sin-excepciones", 0);
    }

    @Test
    @DisplayName("pacto · invalido: otra identidad de servicio o una persona recibe 403 sin leer; sin token 401")
    void otrasIdentidades() throws Exception {
        JsonNode i = interaccion("otra-identidad");
        pedir(i, i.at("/peticion/identidad").asText()).andExpect(status().isForbidden());
        for (String rol : new String[] {"SERVICIO_NUCLEO_FINANCIERO", "CONTABILIDAD", "BACKOFFICE", "PARTICIPANTE"}) {
            pedir(i, rol).andExpect(status().isForbidden());
        }
        mvc.perform(get(i.at("/peticion/ruta").asText())
                        .param("desde", "2026-12-01T00:00:00Z")
                        .param("hasta", "2026-12-31T00:00:00Z"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(excepciones);
    }

    @Test
    @DisplayName("matriz negativa · cualquier otra identidad pide el grupo por su ruta y recibe 403; sin token 401")
    void matrizNegativaDeLaRuta() throws Exception {
        UUID grupo = UUID.randomUUID();
        for (String rol : new String[] {
            "SERVICIO_ENTREGAS", "SERVICIO_GARANTIA", "SERVICIO_NUCLEO_FINANCIERO", "CONTABILIDAD", "PARTICIPANTE"
        }) {
            mvc.perform(get("/aportes/grupos/{grupoId}/excepciones-de-conciliacion", grupo)
                            .param("desde", "2026-12-01T00:00:00Z")
                            .param("hasta", "2026-12-31T00:00:00Z")
                            .with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/aportes/grupos/{grupoId}/excepciones-de-conciliacion", grupo)
                        .param("desde", "2026-12-01T00:00:00Z")
                        .param("hasta", "2026-12-31T00:00:00Z"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(excepciones);
    }

    @Test
    @DisplayName("invalido: un grupo que no es UUID o una fecha ausente es 400 y no llega a la lectura")
    void malFormado() throws Exception {
        mvc.perform(get("/aportes/grupos/{id}/excepciones-de-conciliacion", "no-es-uuid")
                        .param("desde", "2026-12-01T00:00:00Z")
                        .param("hasta", "2026-12-31T00:00:00Z")
                        .with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/aportes/grupos/{id}/excepciones-de-conciliacion", UUID.randomUUID())
                        .param("desde", "2026-12-01T00:00:00Z")
                        .with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(excepciones);
    }

    @Test
    @DisplayName(
            "el token de servicio tal como lo emite identidad (rol BACKOFFICE, servicio en permisos) llega como SERVICIO_TRANSPARENCIA")
    void elTokenRealDelServicioLlegaConSuRol() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/aportes/grupos/{grupoId}/excepciones-de-conciliacion", id)
                .param("desde", "2026-12-01T00:00:00Z")
                .param("hasta", "2026-12-31T00:00:00Z")
                .with(Sesiones.comoServicio("SERVICIO_TRANSPARENCIA")));
        var ctx = org.mockito.ArgumentCaptor.forClass(bo.aportaya.plataforma.dominio.ContextoSesion.class);
        org.mockito.Mockito.verify(excepciones).abiertas(eq(id), any(), any(), ctx.capture());
        assertThat(ctx.getValue().rol()).isEqualTo("SERVICIO_TRANSPARENCIA");
    }
}
