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
import bo.aportaya.kyc.dominio.HechosDeVerificacion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * R-UIF-09 (H4.S3.M4) · la mitad PRODUCTORA del pacto {@code contratos/pactos/organizador-kyc-diligencia-reforzada.json}:
 * el controlador REAL de kyc, con la lectura doblada para que devuelva lo del ejemplo, responde EXACTAMENTE el ejemplo
 * del pacto. La mitad consumidora es {@code DiligenciaReforzadaPactoContratoTest} de organizador.
 *
 * <p>Tres niveles: correcto (aprobada y propia); limite (pendiente, o de otra persona: existe pero no sirve); invalido
 * (inexistente responde existe=false, sin 404; y cualquier identidad que no sea {@code SERVICIO_ORGANIZADOR} recibe 403
 * sin llegar a la lectura).
 */
@PruebaWeb(KycController.class)
class DiligenciaReforzadaPactoWebTest {

    private static final String PACTO = "contratos/pactos/organizador-kyc-diligencia-reforzada.json";
    private static final UUID TITULAR = UUID.fromString("f7000000-0000-4000-8000-000000000101");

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

    private static UUID verificacion(JsonNode i) {
        return UUID.fromString(i.at("/peticion/ejemplo/verificacionId").asText());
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
                }
            }
        }
        return nodo;
    }

    private void kycTiene(JsonNode i, String estado) {
        when(lecturas.hechosDe(eq(verificacion(i)), any()))
                .thenReturn(Optional.of(new HechosDeVerificacion(TITULAR, estado, "AVANZADO")));
    }

    @Test
    @DisplayName("pacto · correcto: aprobada y de quien postula, kyc responde exactamente el ejemplo del pacto")
    void aprobadaPropia() throws Exception {
        JsonNode i = interaccion("aprobada-propia");
        kycTiene(i, "APROBADA");

        assertThat(responder(i)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · limite: de otra persona o todavia pendiente, existe pero no sirve y el pacto lo dice")
    void deOtraPersonaOPendiente() throws Exception {
        JsonNode ajena = interaccion("de-otra-persona");
        kycTiene(ajena, "APROBADA");
        assertThat(responder(ajena)).isEqualTo(ajena.at("/respuesta/ejemplo"));

        JsonNode pendiente = interaccion("pendiente");
        kycTiene(pendiente, "EN_REVISION");
        assertThat(responder(pendiente)).isEqualTo(pendiente.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · invalido: una verificacion inexistente responde existe=false (no 404) y otra identidad de"
            + " servicio recibe 403 sin llegar a la lectura")
    void inexistenteYOtraIdentidad() throws Exception {
        JsonNode inexistente = interaccion("inexistente");
        when(lecturas.hechosDe(eq(verificacion(inexistente)), any())).thenReturn(Optional.empty());
        assertThat(responder(inexistente)).isEqualTo(inexistente.at("/respuesta/ejemplo"));

        org.mockito.Mockito.clearInvocations(lecturas);
        responder(interaccion("otra-identidad"));
        for (String rol : new String[] {"SERVICIO_KYC", "SERVICIO_IDENTIDAD", "BACKOFFICE", "PARTICIPANTE"}) {
            JsonNode i = interaccion("otra-identidad");
            mvc.perform(post(i.at("/peticion/ruta").asText())
                            .with(Sesiones.como(rol))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(i.at("/peticion/ejemplo").toString()))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(interaccion("aprobada-propia").at("/peticion/ruta").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(interaccion("aprobada-propia")
                                .at("/peticion/ejemplo")
                                .toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(lecturas);
    }

    @Test
    @DisplayName("contrato · un cuerpo con un campo no declarado es 400 y no llega a la lectura (lista blanca)")
    void campoNoDeclarado() throws Exception {
        mvc.perform(post("/kyc/diligencias-reforzadas/comprobacion")
                        .with(Sesiones.como("SERVICIO_ORGANIZADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificacionId\":\"" + UUID.randomUUID() + "\",\"usuarioId\":\"" + TITULAR
                                + "\",\"documento\":\"1234567\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(lecturas);
    }
}
