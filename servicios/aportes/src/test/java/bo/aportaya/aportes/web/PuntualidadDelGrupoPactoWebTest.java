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
import bo.aportaya.aportes.aplicacion.ConsultarPuntualidadDelGrupo;
import bo.aportaya.aportes.aplicacion.ConsultarPuntualidadDelGrupo.Cuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H3.S7.M3 · la mitad PRODUCTORA del pacto {@code contratos/pactos/transparencia-aportes-puntualidad-del-grupo.json}: el
 * controlador REAL, con la lectura doblada, responde EXACTAMENTE el ejemplo del pacto. Tres niveles: correcto (dos
 * participantes); limite (un grupo sin cuotas es 200 con la lista vacia, no 404); invalido (otra identidad de servicio, una
 * persona o sin token no llegan a la lectura; un grupo que no es UUID es 400). La mitad consumidora es
 * {@code PeriodosDelCicloPorHttpTest} de transparencia.
 */
@PruebaWeb(AportesController.class)
class PuntualidadDelGrupoPactoWebTest {

    private static final String PACTO = "contratos/pactos/transparencia-aportes-puntualidad-del-grupo.json";
    private static final String RUTA = "/aportes/grupos/{grupoId}/puntualidad-por-participante";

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
    private ConsultarPuntualidadDelGrupo puntualidad;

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

    /** Lo que el dueno tiene guardado, armado desde el ejemplo del pacto para que el controlador lo publique. */
    private ConsultarPuntualidadDelGrupo.Puntualidad desde(JsonNode ejemplo) {
        List<ConsultarPuntualidadDelGrupo.DelParticipante> gente = new java.util.ArrayList<>();
        for (JsonNode p : ejemplo.path("participantes")) {
            UUID participante = UUID.fromString(p.path("participanteId").asText());
            List<Cuota> cuotas = new java.util.ArrayList<>();
            for (JsonNode c : p.path("cuotas")) {
                cuotas.add(new Cuota(
                        participante,
                        UUID.fromString(c.path("obligacionId").asText()),
                        LocalDate.parse(c.path("vencimiento").asText()),
                        c.path("puntual").asBoolean(),
                        true));
            }
            gente.add(new ConsultarPuntualidadDelGrupo.DelParticipante(participante, cuotas));
        }
        return new ConsultarPuntualidadDelGrupo.Puntualidad(
                ejemplo.path("resueltas").asBoolean(), gente);
    }

    private void responde(String id) throws Exception {
        JsonNode i = interaccion(id);
        UUID grupo = UUID.fromString(i.at("/respuesta/ejemplo/grupoId").asText());
        when(puntualidad.de(eq(grupo), any())).thenReturn(desde(i.at("/respuesta/ejemplo")));
        String cuerpo = mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · correcto: dos participantes, aportes responde exactamente el ejemplo")
    void conDatos() throws Exception {
        responde("con-datos");
    }

    @Test
    @DisplayName("pacto · limite: un grupo sin cuotas es 200 con la lista vacia, no 404")
    void sinDatos() throws Exception {
        responde("sin-datos");
    }

    @Test
    @DisplayName("pacto · invalido: otra identidad de servicio o una persona recibe 403 sin leer; sin token 401")
    void otrasIdentidades() throws Exception {
        JsonNode i = interaccion("otra-identidad");
        mvc.perform(get(i.at("/peticion/ruta").asText())
                        .with(Sesiones.como(i.at("/peticion/identidad").asText())))
                .andExpect(status().isForbidden());
        for (String rol : new String[] {
            "SERVICIO_GARANTIA",
            "SERVICIO_ENTREGAS",
            "SERVICIO_NUCLEO_FINANCIERO",
            "CONTABILIDAD",
            "BACKOFFICE",
            "PARTICIPANTE"
        }) {
            mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(i.at("/peticion/ruta").asText())).andExpect(status().isUnauthorized());
        verifyNoInteractions(puntualidad);
    }

    @Test
    @DisplayName("invalido: un grupo que no es UUID es 400 y no llega a la lectura")
    void malFormado() throws Exception {
        mvc.perform(get(RUTA, "no-es-uuid").with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(puntualidad);
    }

    @Test
    @DisplayName("matriz negativa · cualquier otra identidad pide el grupo por su ruta y recibe 403; sin token 401")
    void matrizNegativaDeLaRuta() throws Exception {
        UUID grupo = UUID.randomUUID();
        for (String rol : new String[] {
            "SERVICIO_ENTREGAS", "SERVICIO_GARANTIA", "SERVICIO_NUCLEO_FINANCIERO", "CONTABILIDAD", "PARTICIPANTE"
        }) {
            mvc.perform(get(RUTA, grupo).with(Sesiones.como(rol))).andExpect(status().isForbidden());
        }
        mvc.perform(get(RUTA, grupo)).andExpect(status().isUnauthorized());
        verifyNoInteractions(puntualidad);
    }

    @Test
    @DisplayName(
            "el token de servicio tal como lo emite identidad (rol BACKOFFICE, servicio en permisos) llega como SERVICIO_TRANSPARENCIA")
    void elTokenRealDelServicioLlegaConSuRol() throws Exception {
        UUID id = UUID.randomUUID();
        when(puntualidad.de(eq(id), any())).thenReturn(desde(pacto.at("/interacciones/0/respuesta/ejemplo")));
        mvc.perform(get(RUTA, id).with(Sesiones.comoServicio("SERVICIO_TRANSPARENCIA")));
        var ctx = org.mockito.ArgumentCaptor.forClass(bo.aportaya.plataforma.dominio.ContextoSesion.class);
        org.mockito.Mockito.verify(puntualidad).de(eq(id), ctx.capture());
        assertThat(ctx.getValue().rol()).isEqualTo("SERVICIO_TRANSPARENCIA");
    }
}
