package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.dominio.BorradorOnboardingDatos;
import bo.aportaya.kyc.dominio.ResumenDeDocumento;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H4.S3.M4 (AMB-F5, opcion a) · la mitad PRODUCTORA del pacto {@code contratos/pactos/identidad-kyc-borrador-del-alta.json}:
 * el controlador REAL de kyc, con el caso de uso doblado para que devuelva lo del ejemplo, responde EXACTAMENTE el
 * ejemplo del pacto (mismos campos, mismos valores, nada de mas). Si alguien cambia el contrato de kyc o el mapeo sin
 * el pacto, esta prueba se pone roja; la mitad consumidora es {@code BorradorDelAltaPactoContratoTest} de identidad.
 */
@PruebaWeb(KycController.class)
class BorradorDelAltaPactoWebTest {

    private static final String PACTO = "contratos/pactos/identidad-kyc-borrador-del-alta.json";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas comparacionDeListas;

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

    /** La lectura de R-UIF-09 (otra operacion del mismo controlador); aca no se usa. */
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

    private JsonNode responder(JsonNode interaccion) throws Exception {
        String cuerpo = mvc.perform(post(interaccion.at("/peticion/ruta").asText())
                        .with(Sesiones.como(
                                interaccion.at("/peticion/identidad").asText()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(interaccion.at("/peticion/ejemplo").toString()))
                .andExpect(status().is(interaccion.at("/respuesta/estado").asInt()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return sinNulos(json.readTree(cuerpo));
    }

    /** Un campo ausente y uno en null dicen lo mismo para el consumidor: se comparan sin los null. */
    private static JsonNode sinNulos(JsonNode nodo) {
        if (nodo instanceof ObjectNode objeto) {
            var nombres = new java.util.ArrayList<String>();
            objeto.fieldNames().forEachRemaining(nombres::add);
            for (String n : nombres) {
                if (objeto.get(n).isNull()) {
                    objeto.remove(n);
                } else {
                    sinNulos(objeto.get(n));
                }
            }
        }
        return nodo;
    }

    @Test
    @DisplayName("pacto · correcto: con borrador y documento, kyc responde exactamente el ejemplo del pacto y el numero"
            + " del documento no viaja")
    void borradorYDocumento() throws Exception {
        JsonNode i = interaccion("borrador-y-documento");
        JsonNode ejemplo = i.at("/respuesta/ejemplo");
        JsonNode peticion = i.at("/peticion/ejemplo");
        JsonNode doc = ejemplo.get("documento");
        when(borradores.loDelAlta(
                        eq(peticion.path("correo").asText()),
                        eq(UUID.fromString(peticion.path("usuarioId").asText())),
                        any()))
                .thenReturn(new BorradoresDelAlta.LoDelAlta(
                        Optional.of(json.treeToValue(ejemplo.get("borrador"), BorradorOnboardingDatos.class)),
                        Optional.of(new ResumenDeDocumento(
                                doc.path("tipo").asText(),
                                doc.path("lugarExpedicion").asText(),
                                LocalDate.parse(doc.path("fechaExpiracion").asText())))));

        JsonNode respuesta = responder(i);

        assertThat(respuesta).isEqualTo(ejemplo);
        assertThat(respuesta.at("/documento/numero").isMissingNode()).isTrue();
    }

    @Test
    @DisplayName("pacto · limite: sin borrador ni documento kyc responde un objeto vacio, no un 404")
    void nadaGuardado() throws Exception {
        when(borradores.loDelAlta(any(), any(), any()))
                .thenReturn(new BorradoresDelAlta.LoDelAlta(Optional.empty(), Optional.empty()));
        JsonNode i = interaccion("nada-guardado");

        assertThat(responder(i)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · invalido: la identidad del pacto es la unica que pasa; otro servicio recibe 403 con la misma"
            + " peticion")
    void soloLaIdentidadDelPacto() throws Exception {
        JsonNode i = interaccion("borrador-y-documento");
        mvc.perform(post(i.at("/peticion/ruta").asText())
                        .with(Sesiones.como("SERVICIO_ENTREGAS"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(i.at("/peticion/ejemplo").toString()))
                .andExpect(status().isForbidden());
    }
}
