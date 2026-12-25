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
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMasaDelGrupo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMasaDelGrupo.PorMoneda;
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
 * {@code contratos/pactos/garantia-nucleo-financiero-masa-del-grupo.json}: el controlador REAL, con la lectura doblada,
 * responde EXACTAMENTE el ejemplo del pacto. Tres niveles: correcto (masa en BOB); limite (sin moneda mapeada es 200 con
 * la lista vacia, no 404); invalido (cualquier identidad que no sea {@code SERVICIO_GARANTIA} recibe 403 sin llegar a la
 * lectura; sin token 401; un {@code grupoId} que no es UUID es 400). La mitad consumidora es
 * {@code CifrasDeLosDuenosPorHttpTest} de garantia.
 */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria.class,
            bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad.class
        })
class MasaDelGrupoPactoWebTest {

    private static final String PACTO = "contratos/pactos/garantia-nucleo-financiero-masa-del-grupo.json";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private ConsultarMasaDelGrupo masa;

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

    private void responde(String id) throws Exception {
        JsonNode i = interaccion(id);
        UUID grupo = UUID.fromString(i.at("/respuesta/ejemplo/grupoId").asText());
        List<PorMoneda> lectura = new ArrayList<>();
        for (JsonNode b : i.at("/respuesta/ejemplo/porMoneda")) {
            lectura.add(new PorMoneda(
                    b.path("moneda").asText(), new BigDecimal(b.path("masa").asText())));
        }
        when(masa.de(eq(grupo), any())).thenReturn(lectura);
        String cuerpo = mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · correcto: la masa en BOB; el mayor responde exactamente el ejemplo")
    void conDatos() throws Exception {
        responde("con-datos");
    }

    @Test
    @DisplayName("pacto · limite: sin moneda con mapeo definitivo es 200 con la lista vacia, no 404")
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
            "SERVICIO_ENTREGAS", "SERVICIO_APORTES", "SERVICIO_ERP", "CONTABILIDAD", "BACKOFFICE", "PARTICIPANTE"
        }) {
            mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(i.at("/peticion/ruta").asText())).andExpect(status().isUnauthorized());
        verifyNoInteractions(masa);
    }

    @Test
    @DisplayName("invalido: un grupo que no es UUID es 400 y no llega a la lectura")
    void malFormado() throws Exception {
        mvc.perform(get("/contabilidad/grupos/{id}/masa", "no-es-uuid").with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(masa);
    }

    @Test
    @DisplayName("matriz negativa · cualquier otra identidad pide el grupo por su ruta y recibe 403; sin token 401")
    void matrizNegativaDeLaRuta() throws Exception {
        UUID grupo = UUID.randomUUID();
        for (String rol : new String[] {
            "SERVICIO_TRANSPARENCIA", "SERVICIO_ERP", "SERVICIO_ENTREGAS", "CONTABILIDAD", "PARTICIPANTE"
        }) {
            mvc.perform(get("/contabilidad/grupos/{grupoId}/masa", grupo).with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/contabilidad/grupos/{grupoId}/masa", grupo)).andExpect(status().isUnauthorized());
        verifyNoInteractions(masa);
    }
}
