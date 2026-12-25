package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarHechosDelGrupo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-72 · la mitad PRODUCTORA del pacto {@code contratos/pactos/transparencia-nucleo-financiero-primer-hecho.json}: el
 * controlador REAL responde exactamente sus ejemplos, y solo a {@code SERVICIO_TRANSPARENCIA}.
 */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria.class,
            bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad.class
        })
class PrimerHechoPactoWebTest {

    private static final String PACTO = "contratos/pactos/transparencia-nucleo-financiero-primer-hecho.json";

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

    @Test
    @DisplayName("pacto · con y sin asientos responde exactamente el ejemplo")
    void ejemplos() throws Exception {
        for (String id : new String[] {"con-asientos", "sin-asientos"}) {
            JsonNode i = interaccion(id);
            JsonNode cuando = i.at("/respuesta/ejemplo/ocurridoEn");
            when(hechos.primero(any(), any()))
                    .thenReturn(
                            cuando.isNull() ? Optional.empty() : Optional.of(OffsetDateTime.parse(cuando.asText())));
            String cuerpo = mvc.perform(
                            get(i.at("/peticion/ruta").asText()).with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
        }
    }

    @Test
    @DisplayName("invalido: sin token 401, otra identidad 403, un grupo que no es UUID 400; ninguno llega a la lectura")
    void rechazos() throws Exception {
        String ruta = "/contabilidad/grupos/{id}/hechos/primero";
        mvc.perform(get(ruta, UUID.randomUUID())).andExpect(status().isUnauthorized());
        for (String rol : new String[] {"SERVICIO_ERP", "CONTABILIDAD", "BACKOFFICE", "PARTICIPANTE"}) {
            mvc.perform(get(ruta, UUID.randomUUID()).with(Sesiones.como(rol))).andExpect(status().isForbidden());
        }
        mvc.perform(get(ruta, "no-es-uuid").with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(hechos);
    }

    @Test
    @DisplayName("conteo por grupo: responde el ejemplo de su pacto; 401, 403 y limite fuera de rango 400")
    void conteo() throws Exception {
        String ruta = "/contabilidad/hechos/conteo-por-grupo";
        mvc.perform(get(ruta).param("antesDe", "2026-12-01T00:00:00Z")).andExpect(status().isUnauthorized());
        for (String rol : new String[] {"SERVICIO_ERP", "CONTABILIDAD", "BACKOFFICE", "PARTICIPANTE"}) {
            mvc.perform(get(ruta).param("antesDe", "2026-12-01T00:00:00Z").with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        for (String limite : new String[] {"0", "501"}) {
            mvc.perform(get(ruta)
                            .param("antesDe", "2026-12-01T00:00:00Z")
                            .param("limite", limite)
                            .with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(hechos);

        when(hechos.porGrupo(any(), any(), org.mockito.ArgumentMatchers.eq(500), any()))
                .thenReturn(java.util.List.of(
                        new ConsultarHechosDelGrupo.Conteo(UUID.fromString("f7200000-0000-4000-8000-000000000001"), 3),
                        new ConsultarHechosDelGrupo.Conteo(
                                UUID.fromString("f7200000-0000-4000-8000-000000000002"), 1)));
        String cuerpo = mvc.perform(get(ruta)
                        .param("antesDe", "2026-12-01T00:00:00Z")
                        .with(Sesiones.como("SERVICIO_TRANSPARENCIA")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Path p = Path.of("").toAbsolutePath();
        String conteo = "contratos/pactos/transparencia-nucleo-financiero-conteo-de-hechos.json";
        while (!Files.isRegularFile(p.resolve(conteo))) {
            p = p.getParent();
        }
        assertThat(json.readTree(cuerpo))
                .isEqualTo(json.readTree(Files.readString(p.resolve(conteo), StandardCharsets.UTF_8))
                        .at("/interacciones/0/respuesta/ejemplo"));
    }
}
