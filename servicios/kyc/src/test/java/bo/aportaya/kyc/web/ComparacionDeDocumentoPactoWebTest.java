package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.CompararDocumento;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Condicion 190 · la mitad PRODUCTORA de {@code contratos/pactos/publicidad-kyc-comparar-documento.json}: el controlador real,
 * con la comparacion doblada, responde el ejemplo. La consumidora es {@code DocumentosEnKycPorHttpContratoTest} de publicidad.
 */
@PruebaWeb(KycController.class)
class ComparacionDeDocumentoPactoWebTest {

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas comparacionDeListas;

    private static final String PACTO = "contratos/pactos/publicidad-kyc-comparar-documento.json";
    private static final String RUTA = "/kyc/documentos/comparacion";
    private static final UUID PERSONA = UUID.fromString("f7000000-0000-4000-8000-000000000201");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.ControlDeHuellas controlDeHuellas;

    @MockitoBean
    private CompararDocumento comparacion;

    @MockitoBean
    private DocumentosDelAlta documentos;

    @MockitoBean
    private BorradoresDelAlta borradores;

    @MockitoBean
    private LecturasDelExpediente lecturas;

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

    private MockHttpServletResponse pedir(String cuerpo, String rol) throws Exception {
        var pedido = post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        return mvc.perform(rol == null ? pedido : pedido.with(Sesiones.como(rol)))
                .andReturn()
                .getResponse();
    }

    private MockHttpServletResponse pedir(JsonNode i) throws Exception {
        assertThat(i.at("/peticion/ruta").asText()).isEqualTo(RUTA);
        return pedir(
                i.at("/peticion/ejemplo").toString(),
                i.at("/peticion/identidad").asText());
    }

    @ParameterizedTest
    @ValueSource(strings = {"igual", "mismo-numero", "distinto", "sin-comparar"})
    @DisplayName("pacto · contesta exactamente el ejemplo: cuanto coincide y nada mas")
    void cumpleElPacto(String id) throws Exception {
        JsonNode i = interaccion(id);
        var resultado = CompararDocumento.Resultado.valueOf(
                i.at("/respuesta/ejemplo/resultado").asText());
        when(comparacion.comparar(eq(PERSONA), eq(List.of("1234567 LP", "7654321")), anyString(), any()))
                .thenReturn(resultado);

        var r = pedir(i);
        assertThat(r.getStatus()).isEqualTo(i.at("/respuesta/estado").asInt());
        assertThat(json.readTree(r.getContentAsString())).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · sin la clave de las huellas es 503 con su codigo, no un «distinto»")
    void sinClave() throws Exception {
        JsonNode i = interaccion("sin-clave");
        when(comparacion.comparar(any(), any(), any(), any()))
                .thenThrow(new ServicioNoDisponible(CodigoError.de(143, 17), "sin clave", 300));

        var r = pedir(i);
        assertThat(r.getStatus()).isEqualTo(i.at("/respuesta/estado").asInt());
        assertThat(json.readTree(r.getContentAsString()).path("codigo")).isEqualTo(i.at("/respuesta/ejemplo/codigo"));
    }

    @Test
    @DisplayName("rechaza cualquier otra identidad (403) y sin sesion (401), sin llegar a comparar")
    void soloPublicidad() throws Exception {
        JsonNode i = interaccion("otra-identidad");
        assertThat(pedir(i).getStatus()).isEqualTo(i.at("/respuesta/estado").asInt());
        String cuerpo = i.at("/peticion/ejemplo").toString();
        for (String rol : List.of(
                "SERVICIO_KYC", "SERVICIO_IDENTIDAD", "SERVICIO_NUCLEO_FINANCIERO", "BACKOFFICE", "PARTICIPANTE")) {
            assertThat(pedir(cuerpo, rol).getStatus()).as(rol).isEqualTo(403);
        }
        assertThat(pedir(cuerpo, null).getStatus()).isEqualTo(401);
        verifyNoInteractions(comparacion);
    }

    @Test
    @DisplayName("rechaza ninguno, mas de 20, uno demasiado largo o un campo de mas (400) sin repetir el documento")
    void fueraDelContrato() throws Exception {
        String largo = "9".repeat(41);
        String veintiuno = String.join(",", Collections.nCopies(21, "\"1234567\""));
        for (String documentos : List.of("[]", "[" + veintiuno + "]", "[\"" + largo + "\"]", "[\"\"]")) {
            var r = pedir(
                    "{\"usuarioId\":\"" + PERSONA + "\",\"documentos\":" + documentos + "}", "SERVICIO_PUBLICIDAD");
            assertThat(r.getStatus()).as(documentos).isEqualTo(400);
            assertThat(r.getContentAsString()).doesNotContain(largo, "1234567");
        }
        assertThat(pedir(
                                "{\"usuarioId\":\"" + PERSONA + "\",\"documentos\":[\"1234567\"],\"nombre\":\"x\"}",
                                "SERVICIO_PUBLICIDAD")
                        .getStatus())
                .isEqualTo(400);
        verifyNoInteractions(comparacion);
    }
}
