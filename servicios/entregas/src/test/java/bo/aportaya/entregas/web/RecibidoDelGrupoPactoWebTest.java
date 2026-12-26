package bo.aportaya.entregas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.aplicacion.ConsultarRecibidoDelGrupo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-67 (dec8, decision de Pablo 2026-12-10) · la mitad PRODUCTORA del pacto
 * {@code contratos/pactos/garantia-entregas-recibido-del-grupo.json}: el controlador REAL, con la lectura doblada,
 * responde EXACTAMENTE el ejemplo del pacto. Tres niveles: correcto (un participante con su entrega neta); limite (un
 * grupo sin entregas es 200 con la lista vacia, no 404); invalido (otra identidad de servicio, una persona o sin token no
 * llegan a la lectura; un grupo que no es UUID es 400). La mitad consumidora es {@code CifrasDeLosDuenosPorHttpTest}.
 */
@PruebaWeb(EntregasController.class)
class RecibidoDelGrupoPactoWebTest {

    private static final String PACTO = "contratos/pactos/garantia-entregas-recibido-del-grupo.json";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    @MockitoBean
    private ConsultarEntregas consultas;

    @MockitoBean
    private ConsultarMiCobro miCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RetomarEntregaFallida retomas;

    @MockitoBean
    private ConsultarRecibidoDelGrupo recibido;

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
    private List<ConsultarRecibidoDelGrupo.EnUnaMoneda> desde(JsonNode ejemplo) {
        List<ConsultarRecibidoDelGrupo.EnUnaMoneda> salida = new ArrayList<>();
        for (JsonNode b : ejemplo.path("porMoneda")) {
            String moneda = b.path("moneda").asText();
            List<ConsultarRecibidoDelGrupo.DeUnParticipante> filas = new ArrayList<>();
            for (JsonNode f : b.path("porParticipante")) {
                filas.add(new ConsultarRecibidoDelGrupo.DeUnParticipante(
                        moneda,
                        UUID.fromString(f.path("participanteId").asText()),
                        new BigDecimal(f.path("recibido").asText())));
            }
            salida.add(new ConsultarRecibidoDelGrupo.EnUnaMoneda(
                    moneda, new BigDecimal(b.path("total").asText()), filas));
        }
        return salida;
    }

    private void responde(String id) throws Exception {
        JsonNode i = interaccion(id);
        UUID grupo = UUID.fromString(i.at("/respuesta/ejemplo/grupoId").asText());
        when(recibido.de(eq(grupo), any())).thenReturn(desde(i.at("/respuesta/ejemplo")));
        String cuerpo = mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · correcto: dos participantes, entregas responde exactamente el ejemplo")
    void conDatos() throws Exception {
        responde("con-datos");
    }

    @Test
    @DisplayName("pacto · limite: un grupo sin entregas es 200 con la lista vacia, no 404")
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
            "SERVICIO_APORTES",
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
        verifyNoInteractions(recibido);
    }

    @Test
    @DisplayName("invalido: un grupo que no es UUID es 400 y no llega a la lectura")
    void malFormado() throws Exception {
        mvc.perform(get("/entregas/grupos/{id}/recibido-por-participante", "no-es-uuid")
                        .with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(recibido);
    }

    @Test
    @DisplayName("matriz negativa · cualquier otra identidad pide el grupo por su ruta y recibe 403; sin token 401")
    void matrizNegativaDeLaRuta() throws Exception {
        UUID grupo = UUID.randomUUID();
        for (String rol : new String[] {
            "SERVICIO_APORTES", "SERVICIO_TRANSPARENCIA", "SERVICIO_NUCLEO_FINANCIERO", "BACKOFFICE", "PARTICIPANTE"
        }) {
            mvc.perform(get("/entregas/grupos/{grupoId}/recibido-por-participante", grupo)
                            .with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/entregas/grupos/{grupoId}/recibido-por-participante", grupo))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(recibido);
    }

    @Test
    @DisplayName(
            "el token de servicio tal como lo emite identidad (rol BACKOFFICE, servicio en permisos) llega como SERVICIO_GARANTIA")
    void elTokenRealDelServicioLlegaConSuRol() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/entregas/grupos/{grupoId}/recibido-por-participante", id)
                .with(Sesiones.comoServicio("SERVICIO_GARANTIA")));
        var ctx = org.mockito.ArgumentCaptor.forClass(bo.aportaya.plataforma.dominio.ContextoSesion.class);
        org.mockito.Mockito.verify(recibido).de(eq(id), ctx.capture());
        assertThat(ctx.getValue().rol()).isEqualTo("SERVICIO_GARANTIA");
    }
}
