package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas;
import bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas.Coincidencia;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * Condicion 125 · la mitad PRODUCTORA de {@code cumplimiento-kyc-documentos-de-listas.json}: el controlador real contesta
 * los ejemplos del pacto, y solo a la identidad de servicio de cumplimiento. Datos sinteticos.
 */
@PruebaWeb(KycController.class)
class DocumentosDeListasPactoWebTest {

    private static final String PACTO = "contratos/pactos/cumplimiento-kyc-documentos-de-listas.json";
    private static final UUID ANA = UUID.fromString("e1250000-0000-4000-8000-000000000011");
    private static final UUID BETO = UUID.fromString("e1250000-0000-4000-8000-000000000012");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private DocumentosDelAlta documentos;

    @MockitoBean
    private BorradoresDelAlta borradores;

    @MockitoBean
    private LecturasDelExpediente lecturas;

    @MockitoBean
    private CompararDocumentosDeListas comparacion;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.ControlDeHuellas huellas;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.CompararDocumento comparacionDeUno;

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
    @DisplayName("pacto · correcto y limite: contesta los ejemplos, tambien cuando no coincide nadie")
    void cumpleElPacto() throws Exception {
        when(comparacion.coincidencias(any(), any(), any()))
                .thenReturn(List.of(
                        new Coincidencia(0, ANA, Comparacion.IGUAL),
                        new Coincidencia(1, BETO, Comparacion.MISMO_NUMERO)));
        cumple("coinciden");
        when(comparacion.coincidencias(any(), any(), any())).thenReturn(List.of());
        cumple("ninguna");
        when(comparacion.sinComparar(eq(List.of(ANA, BETO)), any(), any())).thenReturn(java.util.Set.of(BETO));
        cumple("sin-comparar");
    }

    @Test
    @DisplayName("rechaza a cualquier otra identidad (403), sin sesion (401) y un pedido fuera del contrato (400)")
    void soloCumplimiento() throws Exception {
        String uno = "{\"documentos\":[{\"numero\":\"1234567\"}]}";
        String otro = "{\"usuarioIds\":[\"" + ANA + "\"]}";
        for (var ajeno : AJENOS) {
            pedir("/kyc/documentos/coincidencias", uno, ajeno).andExpect(status().isForbidden());
            pedir("/kyc/documentos/sin-comparar", otro, ajeno).andExpect(status().isForbidden());
        }
        cumpleElRechazo();
        mvc.perform(post("/kyc/documentos/coincidencias")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(uno))
                .andExpect(status().isUnauthorized());
        var servicio = Sesiones.como("SERVICIO_CUMPLIMIENTO");
        String demasiados = String.join(",", Collections.nCopies(201, "{\"numero\":\"1234567\"}"));
        for (String malo : List.of(
                "{\"documentos\":[" + demasiados + "]}",
                "{\"documentos\":[]}",
                "{\"documentos\":[{\"numero\":\"1234567\",\"nombre\":\"Ana\"}]}")) {
            pedir("/kyc/documentos/coincidencias", malo, servicio).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(comparacion);
    }

    private void cumpleElRechazo() throws Exception {
        JsonNode i = interaccion("otra-identidad");
        pedir(
                        i.at("/peticion/ruta").asText(),
                        i.at("/peticion/ejemplo").toString(),
                        Sesiones.como(i.at("/peticion/identidad").asText()))
                .andExpect(status().isForbidden());
    }
}
