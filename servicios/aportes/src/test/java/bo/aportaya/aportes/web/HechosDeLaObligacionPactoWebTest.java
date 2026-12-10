package bo.aportaya.aportes.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarAportadoDelGrupo;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarHechosDeLaObligacion;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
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
 * H1.S2.M2 · la mitad PRODUCTORA del pacto {@code contratos/pactos/garantia-aportes-hechos-de-la-obligacion.json}: el
 * controlador REAL, con la lectura doblada, responde EXACTAMENTE el ejemplo del pacto. Tres niveles: correcto (vencida con
 * dias de mora); limite (saldada: saldo cero y 0 dias, es 200; una obligacion que no existe es 404 sin cuerpo); invalido
 * (otra identidad de servicio, una persona o sin token no llegan a la lectura; un id que no es UUID es 400). La mitad
 * consumidora es {@code HechosDeLaObligacionPorHttpTest} de garantia.
 */
@PruebaWeb(AportesController.class)
class HechosDeLaObligacionPactoWebTest {

    private static final String PACTO = "contratos/pactos/garantia-aportes-hechos-de-la-obligacion.json";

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
    private ConsultarHechosDeLaObligacion hechos;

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

    private static ConsultarHechosDeLaObligacion.Hechos desde(JsonNode e) {
        return new ConsultarHechosDeLaObligacion.Hechos(
                UUID.fromString(e.path("obligacionId").asText()),
                UUID.fromString(e.path("grupoId").asText()),
                UUID.fromString(e.path("periodoId").asText()),
                UUID.fromString(e.path("cupoId").asText()),
                UUID.fromString(e.path("participanteId").asText()),
                e.path("tipo").asText(),
                e.path("estado").asText(),
                Dinero.de(
                        new BigDecimal(e.at("/saldoPendiente/monto").asText()),
                        Moneda.valueOf(e.at("/saldoPendiente/moneda").asText())),
                e.path("diasMora").asInt());
    }

    private void responde(String id) throws Exception {
        JsonNode i = interaccion(id);
        UUID obligacion =
                UUID.fromString(i.at("/respuesta/ejemplo/obligacionId").asText());
        when(hechos.de(eq(obligacion), any())).thenReturn(Optional.of(desde(i.at("/respuesta/ejemplo"))));
        String cuerpo = mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · correcto: una cuota vencida, aportes responde exactamente el ejemplo (saldo y dias de mora)")
    void vencida() throws Exception {
        responde("vencida");
    }

    @Test
    @DisplayName("pacto · limite: una cuota saldada es 200 con saldo 0.00 y 0 dias de mora")
    void saldada() throws Exception {
        responde("saldada");
    }

    @Test
    @DisplayName("pacto · limite: una obligacion que no existe es 404 sin cuerpo")
    void noExiste() throws Exception {
        JsonNode i = interaccion("no-existe");
        when(hechos.de(any(), any())).thenReturn(Optional.empty());
        mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("pacto · invalido: otra identidad de servicio o una persona recibe 403 sin leer; sin token 401")
    void otrasIdentidades() throws Exception {
        JsonNode i = interaccion("otra-identidad");
        mvc.perform(get(i.at("/peticion/ruta").asText())
                        .with(Sesiones.como(i.at("/peticion/identidad").asText())))
                .andExpect(status().isForbidden());
        for (String rol : new String[] {
            "SERVICIO_ENTREGAS", "SERVICIO_NUCLEO_FINANCIERO", "CONTABILIDAD", "BACKOFFICE", "PARTICIPANTE"
        }) {
            mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(i.at("/peticion/ruta").asText())).andExpect(status().isUnauthorized());
        verifyNoInteractions(hechos);
    }

    @Test
    @DisplayName("invalido: una obligacion que no es UUID es 400 y no llega a la lectura")
    void malFormado() throws Exception {
        mvc.perform(get("/aportes/obligaciones/{id}/hechos", "no-es-uuid").with(Sesiones.como("SERVICIO_GARANTIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(hechos);
    }
}
