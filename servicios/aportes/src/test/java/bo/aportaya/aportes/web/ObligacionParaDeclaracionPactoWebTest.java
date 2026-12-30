package bo.aportaya.aportes.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarAportadoDelGrupo;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionParaDeclaracion;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * dec9 lote5 (H3.S1.M1) · la mitad PRODUCTORA del pacto
 * {@code contratos/pactos/garantia-aportes-obligacion-para-declaracion.json}: el controlador REAL, con la lectura doblada,
 * responde EXACTAMENTE el ejemplo del pacto. Tres niveles: correcto (obligacion en mora); limite (inexistente es 404);
 * invalido (otra identidad de servicio, una persona o sin token no llegan a la lectura; un id que no es UUID es 400). La
 * mitad consumidora es {@code ObligacionesEnMoraPorHttpTest} de garantia.
 */
@PruebaWeb(AportesController.class)
class ObligacionParaDeclaracionPactoWebTest {

    private static final String PACTO = "contratos/pactos/garantia-aportes-obligacion-para-declaracion.json";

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
    private bo.aportaya.aportes.aplicacion.CU21PagarConSaldo conSaldo;

    @MockitoBean
    private ConsultarAportadoDelGrupo aportado;

    @MockitoBean
    private ConsultarObligacionParaDeclaracion paraDeclaracion;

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

    @Test
    @DisplayName("pacto · correcto: aportes responde exactamente el ejemplo de la obligacion en mora")
    void enMora() throws Exception {
        JsonNode i = interaccion("en-mora");
        JsonNode e = i.at("/respuesta/ejemplo");
        UUID id = UUID.fromString(e.path("obligacionId").asText());
        when(paraDeclaracion.de(eq(id), any()))
                .thenReturn(Optional.of(new ConsultarObligacionParaDeclaracion.Obligacion(
                        id,
                        UUID.fromString(e.path("grupoId").asText()),
                        UUID.fromString(e.path("periodoId").asText()),
                        UUID.fromString(e.path("cupoId").asText()),
                        UUID.fromString(e.path("participanteId").asText()),
                        new BigDecimal(e.path("saldoPendiente").asText()),
                        e.path("moneda").asText(),
                        e.path("diasMora").asInt(),
                        e.path("estado").asText(),
                        java.time.LocalDate.parse(e.path("finDeGracia").asText()),
                        e.path("pagoEnProceso").asBoolean())));

        String cuerpo = mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(json.readTree(cuerpo)).isEqualTo(e);
    }

    @Test
    @DisplayName("pacto · limite: una obligacion inexistente es 404 con el codigo del pacto, no un 404 vacio")
    void inexistente() throws Exception {
        JsonNode i = interaccion("inexistente");
        when(paraDeclaracion.de(any(), any())).thenReturn(Optional.empty());

        mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo")
                        .value(i.at("/respuesta/ejemplo/codigo").asText()))
                .andExpect(jsonPath("$.mensaje")
                        .value(i.at("/respuesta/ejemplo/mensaje").asText()));
    }

    @Test
    @DisplayName("pacto · invalido: otra identidad de servicio o una persona recibe 403 sin leer; sin token 401")
    void otrasIdentidades() throws Exception {
        JsonNode i = interaccion("otra-identidad");
        mvc.perform(get(i.at("/peticion/ruta").asText())
                        .with(Sesiones.como(i.at("/peticion/identidad").asText())))
                .andExpect(status().isForbidden());
        for (String rol : new String[] {
            "SERVICIO_ENTREGAS",
            "SERVICIO_NUCLEO_FINANCIERO",
            "SERVICIO_TRANSPARENCIA",
            "CONTABILIDAD",
            "BACKOFFICE",
            "PARTICIPANTE"
        }) {
            mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(i.at("/peticion/ruta").asText())).andExpect(status().isUnauthorized());
        verifyNoInteractions(paraDeclaracion);
    }

    @Test
    @DisplayName("invalido: una obligacion que no es UUID es 400 y no llega a la lectura")
    void malFormado() throws Exception {
        mvc.perform(get("/aportes/obligaciones/{id}/para-declaracion", "no-es-uuid")
                        .with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(paraDeclaracion);
    }

    @Test
    @DisplayName(
            "matriz negativa · cualquier otra identidad pide la obligacion por su ruta y recibe 403; sin token 401")
    void matrizNegativaDeLaRuta() throws Exception {
        UUID obligacion = UUID.randomUUID();
        for (String rol : new String[] {
            "SERVICIO_ENTREGAS", "SERVICIO_TRANSPARENCIA", "SERVICIO_NUCLEO_FINANCIERO", "CONTABILIDAD", "PARTICIPANTE"
        }) {
            mvc.perform(get("/aportes/obligaciones/{obligacionId}/para-declaracion", obligacion)
                            .with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/aportes/obligaciones/{obligacionId}/para-declaracion", obligacion))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(paraDeclaracion);
    }

    @Test
    @DisplayName(
            "el token de servicio tal como lo emite identidad (rol BACKOFFICE, servicio en permisos) llega como SERVICIO_GARANTIA")
    void elTokenRealDelServicioLlegaConSuRol() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/aportes/obligaciones/{obligacionId}/para-declaracion", id)
                .with(Sesiones.comoServicio("SERVICIO_GARANTIA")));
        var ctx = org.mockito.ArgumentCaptor.forClass(bo.aportaya.plataforma.dominio.ContextoSesion.class);
        org.mockito.Mockito.verify(paraDeclaracion).de(eq(id), ctx.capture());
        assertThat(ctx.getValue().rol()).isEqualTo("SERVICIO_GARANTIA");
    }
}
