package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldoDelPozo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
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

/**
 * H3.S1.M5 · la mitad PRODUCTORA del pacto {@code contratos/pactos/aportes-nucleo-financiero-saldo-del-pozo.json}: el
 * controlador REAL, con la lectura doblada, responde EXACTAMENTE el ejemplo del pacto. La mitad consumidora es
 * {@code SaldoDelPozoPorHttpTest} de aportes; la lectura contra PostgreSQL real, {@code CU132SaldoDelPozoTest}.
 *
 * <p>Tres niveles: correcto (saldo del ejemplo), limite (pozo en cero responde 200 y no 404), invalido (cualquier identidad
 * que no sea {@code SERVICIO_APORTES} recibe 403 sin llegar a la lectura; sin token 401; un {@code grupoId} que no es UUID
 * es 400; una moneda desconocida, 422 AP-CU132-04).
 */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria.class,
            bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad.class
        })
class SaldoDelPozoPactoWebTest {

    private static final String PACTO = "contratos/pactos/aportes-nucleo-financiero-saldo-del-pozo.json";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private ConsultarSaldoDelPozo pozo;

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
                .param("moneda", i.at("/peticion/consulta/moneda").asText())
                .with(Sesiones.como(rol)));
    }

    @Test
    @DisplayName("pacto · correcto: el mayor responde exactamente el ejemplo (Bs 1500.00)")
    void conSaldo() throws Exception {
        JsonNode i = interaccion("con-saldo");
        when(pozo.de(eq(UUID.fromString("f1320000-0000-4000-8000-000000000001")), eq(Moneda.BOB), any()))
                .thenReturn(Dinero.de("1500.00", Moneda.BOB));

        String cuerpo = pedir(i, "SERVICIO_APORTES")
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · limite: un grupo sin asientos responde 0.00 con 200, no 404")
    void sinAsientos() throws Exception {
        JsonNode i = interaccion("sin-asientos");
        when(pozo.de(any(), any(), any())).thenReturn(Dinero.cero(Moneda.BOB));

        String cuerpo = pedir(i, "SERVICIO_APORTES")
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · invalido: otra identidad (PARTICIPANTE, SERVICIO_ERP, SERVICIO_TRANSPARENCIA) → 403 sin leer el mayor")
    void otraIdentidad() throws Exception {
        JsonNode i = interaccion("con-saldo");
        for (String rol : new String[] {"PARTICIPANTE", "SERVICIO_ERP", "SERVICIO_TRANSPARENCIA", "SERVICIO_ENTREGAS"}) {
            pedir(i, rol).andExpect(status().isForbidden());
        }
        // Recurso ajeno (BOLA): ningun rol que no sea el del servicio lee el pozo de un grupo, ni con el id de otro.
        mvc.perform(get("/contabilidad/grupos/{grupoId}/saldo-del-pozo", UUID.randomUUID())
                        .param("moneda", "BOB")
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(pozo);
    }

    @Test
    @DisplayName("pacto · invalido: sin token 401; grupoId que no es UUID 400; moneda desconocida 422 (AP-CU132-04)")
    void entradaInvalida() throws Exception {
        JsonNode i = interaccion("con-saldo");
        mvc.perform(get(i.at("/peticion/ruta").asText()).param("moneda", "BOB")).andExpect(status().isUnauthorized());
        mvc.perform(get("/contabilidad/grupos/no-es-uuid/saldo-del-pozo")
                        .param("moneda", "BOB")
                        .with(Sesiones.como("SERVICIO_APORTES")))
                .andExpect(status().isBadRequest());
        mvc.perform(get(i.at("/peticion/ruta").asText())
                        .param("moneda", "EUR")
                        .with(Sesiones.como("SERVICIO_APORTES")))
                .andExpect(status().isUnprocessableEntity());
        verifyNoInteractions(pozo);
    }
}
