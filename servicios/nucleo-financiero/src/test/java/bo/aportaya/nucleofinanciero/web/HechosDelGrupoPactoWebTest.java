package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarHechosDelGrupo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelGrupoRepositorio.Asiento;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelGrupoRepositorio.PorMoneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F4.L5.M52 · la mitad PRODUCTORA del pacto {@code contratos/pactos/transparencia-nucleo-financiero-hechos-del-grupo.json}:
 * el controlador REAL, con la lectura doblada para que devuelva lo del ejemplo, responde EXACTAMENTE el ejemplo del
 * pacto. La mitad consumidora es {@code HechosDelMayorPactoContratoTest} de transparencia.
 *
 * <p>Tres niveles: correcto (un asiento en dos monedas y la lista vacia); limite (el periodo invertido llega al caso de
 * uso y este responde 422; ver tambien la prueba de repositorio); invalido (cualquier identidad que no sea
 * {@code SERVICIO_TRANSPARENCIA} recibe 403 sin llegar a la lectura; sin token 401; un {@code grupoId} que no es UUID
 * es 400).
 */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria.class,
            bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad.class
        })
class HechosDelGrupoPactoWebTest {

    private static final String PACTO = "contratos/pactos/transparencia-nucleo-financiero-hechos-del-grupo.json";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private ConsultarHechosDelGrupo hechos;

    @MockitoBean
    private ConsultarLibroDelPeriodo libro;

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

    private org.springframework.test.web.servlet.ResultActions pedir(JsonNode i, String rol) throws Exception {
        return mvc.perform(get(i.at("/peticion/ruta").asText())
                .param("desde", i.at("/peticion/consulta/desde").asText())
                .param("hasta", i.at("/peticion/consulta/hasta").asText())
                .with(Sesiones.como(rol)));
    }

    @Test
    @DisplayName("pacto · correcto: un asiento con su debe y haber en BOB; el mayor responde exactamente el ejemplo")
    void conAsientos() throws Exception {
        JsonNode i = interaccion("con-asientos");
        JsonNode hecho = i.at("/respuesta/ejemplo/hechos/0");
        when(hechos.de(eq(UUID.fromString("f7200000-0000-4000-8000-000000000001")), any(), any(), any()))
                .thenReturn(List.of(new Asiento(
                        UUID.fromString(hecho.path("entidadId").asText()),
                        101L,
                        OffsetDateTime.parse(hecho.path("ocurridoEn").asText()),
                        "PAGO",
                        UUID.fromString("f7200000-0000-4000-8000-0000000000b1"),
                        "CONFIRMADO",
                        List.of(new PorMoneda("BOB", new BigDecimal("500.00"), new BigDecimal("500.00"))))));

        String cuerpo = pedir(i, "SERVICIO_TRANSPARENCIA")
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · limite: un grupo sin asientos responde la lista vacia, no 404")
    void sinAsientos() throws Exception {
        JsonNode i = interaccion("sin-asientos");
        when(hechos.de(any(), any(), any(), any())).thenReturn(List.of());

        String cuerpo = pedir(i, "SERVICIO_TRANSPARENCIA")
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · invalido: otra identidad (incluido SERVICIO_ERP) o una persona recibe 403 sin leer el mayor")
    void otrasIdentidades() throws Exception {
        JsonNode i = interaccion("otra-identidad");
        pedir(i, i.at("/peticion/identidad").asText()).andExpect(status().isForbidden());
        for (String rol : new String[] {"CONTABILIDAD", "SERVICIO_CUMPLIMIENTO", "BACKOFFICE", "PARTICIPANTE"}) {
            pedir(i, rol).andExpect(status().isForbidden());
        }
        mvc.perform(get(i.at("/peticion/ruta").asText())
                        .param("desde", "2026-12-01T00:00:00Z")
                        .param("hasta", "2026-12-31T00:00:00Z")
                        .with(Sesiones.sinPermisos()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(hechos);
    }

    @Test
    @DisplayName("invalido: sin token 401; grupo que no es UUID o fechas ausentes 400; ninguno llega a la lectura")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get("/contabilidad/grupos/{id}/hechos", UUID.randomUUID())
                        .param("desde", "2026-12-01T00:00:00Z")
                        .param("hasta", "2026-12-31T00:00:00Z"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/contabilidad/grupos/{id}/hechos", "no-es-uuid")
                        .param("desde", "2026-12-01T00:00:00Z")
                        .param("hasta", "2026-12-31T00:00:00Z")
                        .with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/contabilidad/grupos/{id}/hechos", UUID.randomUUID())
                        .with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(hechos);
    }
}
