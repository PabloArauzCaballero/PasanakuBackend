package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.dominio.AprobadaVigente;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * La mitad PRODUCTORA del pacto {@code contratos/pactos/identidad-kyc-aprobadas-vigentes.json}: el controlador REAL de
 * kyc, con la lectura doblada, responde EXACTAMENTE el ejemplo. La mitad consumidora es
 * {@code AprobadasVigentesPactoContratoTest} de identidad.
 */
@PruebaWeb(KycController.class)
class AprobadasVigentesPactoWebTest {

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas comparacionDeListas;

    private static final String PACTO = "contratos/pactos/identidad-kyc-aprobadas-vigentes.json";
    private static final UUID APROBADA = UUID.fromString("f1650000-0000-4000-8000-000000000101");
    private static final UUID EN_REVISION = UUID.fromString("f1650000-0000-4000-8000-000000000102");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.ControlDeHuellas controlDeHuellas;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.CompararDocumento comparacion;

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

    private String responder(JsonNode i, int estado) throws Exception {
        return mvc.perform(post(i.at("/peticion/ruta").asText())
                        .with(Sesiones.como(i.at("/peticion/identidad").asText()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(i.at("/peticion/ejemplo").toString()))
                .andExpect(status().is(estado))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    @Test
    @DisplayName("pacto · correcto y limite: vuelve solo la aprobada, y lista vacia si no hay ninguna")
    void unaDeDosYNinguna() throws Exception {
        when(lecturas.aprobadasVigentes(eq(List.of(APROBADA, EN_REVISION)), any()))
                .thenReturn(List.of(new AprobadaVigente(
                        APROBADA,
                        UUID.fromString("f1650000-0000-4000-8000-000000000001"),
                        "AVANZADO",
                        UUID.fromString("f1650000-0000-4000-8000-000000000201"))));
        when(lecturas.aprobadasVigentes(eq(List.of(EN_REVISION)), any())).thenReturn(List.of());

        for (String id : List.of("una-de-dos", "ninguna")) {
            JsonNode i = interaccion(id);
            assertThat(json.readTree(responder(i, 200))).as(id).isEqualTo(i.at("/respuesta/ejemplo"));
        }
    }

    @Test
    @DisplayName("pacto · rechaza: otra identidad de servicio es 403 y mas de 100 personas es 400, sin llegar a leer")
    void otraIdentidadYDemasiadas() throws Exception {
        responder(interaccion("otra-identidad"), 403);

        var ids = json.createArrayNode();
        for (int n = 0; n < 101; n++) {
            ids.add(UUID.randomUUID().toString());
        }
        mvc.perform(post("/kyc/verificaciones/aprobadas-vigentes")
                        .with(Sesiones.como("SERVICIO_IDENTIDAD"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.createObjectNode().set("usuarioIds", ids).toString()))
                .andExpect(status().is4xxClientError());

        verifyNoInteractions(lecturas);
    }
}
