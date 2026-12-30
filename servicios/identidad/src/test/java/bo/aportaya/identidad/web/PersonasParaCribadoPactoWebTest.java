package bo.aportaya.identidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.ConsultarPersonasParaCribado;
import bo.aportaya.identidad.dominio.PersonaParaCribar;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Condicion 125 · la mitad PRODUCTORA de {@code cumplimiento-identidad-personas-para-cribado.json}: el controlador real
 * contesta los ejemplos del pacto, y solo a la identidad de servicio de cumplimiento. Datos sinteticos.
 */
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
class PersonasParaCribadoPactoWebTest {

    private static final String PACTO = "contratos/pactos/cumplimiento-identidad-personas-para-cribado.json";
    private static final String RUTA = "/usuarios/cribado/consulta";
    private static final PersonaParaCribar ANA = new PersonaParaCribar(
            UUID.fromString("e1250000-0000-4000-8000-000000000011"), "Ana Sintetica", LocalDate.of(1990, 1, 2));
    private static final PersonaParaCribar BETO =
            new PersonaParaCribar(UUID.fromString("e1250000-0000-4000-8000-000000000012"), "Beto Sintetico", null);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private ConsultarPersonasParaCribado cribado;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarNombreDelTitular nombreDelTitular;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsumirInvitacion consumirInvitacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ValidarTokenDeInvitacion validacionDeInvitacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario cu01;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.BuscarPorTelefono busqueda;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EmitirTokenDeInvitacion tokens;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.SolicitarVerificacionCorreo solicitarCorreo;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo confirmarCorreo;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarMiPerfil consultarMiPerfil;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EmitirTokenDeAlta tokenDeAlta;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarTitulares titulares;

    @MockitoBean
    private OperadorQueOrigina operador;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ComprobarVerificacionDeCorreo comprobacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU07FotoDePerfil fotoDePerfil;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarNivelKyc nivelesKyc;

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

    private ResultActions pedir(String ruta, String cuerpo, RequestPostProcessor sesion) throws Exception {
        return mvc.perform(
                post(ruta).with(sesion).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    /** El productor contesta exactamente el ejemplo del pacto; un campo en null y uno ausente dicen lo mismo. */
    private void cumple(String id) throws Exception {
        JsonNode i = interaccion(id);
        String cuerpo = pedir(
                        i.at("/peticion/ruta").asText(),
                        i.at("/peticion/ejemplo").toString(),
                        Sesiones.como(i.at("/peticion/identidad").asText()))
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(sinNulos(json.readTree(cuerpo))).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    private static JsonNode sinNulos(JsonNode nodo) {
        nodo.forEach(n -> sinNulos(n));
        if (nodo instanceof ObjectNode objeto) {
            objeto.properties().removeIf(e -> e.getValue().isNull());
        }
        return nodo;
    }

    private static final List<RequestPostProcessor> AJENOS = List.of(
            Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_VER", "CRIBADO_RESOLVER", "DATOS_SENSIBLES_LEER"),
            Sesiones.como("SERVICIO_KYC"),
            Sesiones.como("SERVICIO_IDENTIDAD"),
            Sesiones.como("PARTICIPANTE"));

    @Test
    @DisplayName("pacto · correcto y limite: contesta la pagina, a una persona sola y a una que no existe")
    void cumpleElPacto() throws Exception {
        when(cribado.despuesDe(eq(UUID.fromString("e1250000-0000-4000-8000-000000000010")), eq(2), any(), any()))
                .thenReturn(List.of(ANA, BETO));
        when(cribado.de(eq(List.of(BETO.usuarioId())), any(), any())).thenReturn(List.of(BETO));
        cumple("pagina");
        cumple("por-id");
        cumple("id-sin-cuenta");
    }

    @Test
    @DisplayName("rechaza a cualquier otra identidad (403), sin sesion (401) y un pedido fuera del contrato (400)")
    void soloCumplimiento() throws Exception {
        JsonNode otra = interaccion("otra-identidad");
        String cuerpo = otra.at("/peticion/ejemplo").toString();
        for (var ajeno : AJENOS) {
            pedir(RUTA, cuerpo, ajeno).andExpect(status().isForbidden());
        }
        pedir(RUTA, cuerpo, Sesiones.como(otra.at("/peticion/identidad").asText()))
                .andExpect(status().isForbidden());
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isUnauthorized());
        String demasiados = String.join(",", Collections.nCopies(201, "\"" + ANA.usuarioId() + "\""));
        for (String malo : List.of(
                "{\"limite\":201}", "{\"limite\":0}", "{\"usuarioIds\":[" + demasiados + "]}", "{\"correo\":\"x\"}")) {
            pedir(RUTA, malo, Sesiones.como("SERVICIO_CUMPLIMIENTO")).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cribado);
    }
}
