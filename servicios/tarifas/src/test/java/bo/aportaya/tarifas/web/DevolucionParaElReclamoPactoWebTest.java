package bo.aportaya.tarifas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import bo.aportaya.tarifas.aplicacion.DevolucionParaElReclamo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** La mitad PRODUCTORA de {@code contratos/pactos/cumplimiento-tarifas-devolucion-del-reclamo.json}. */
@PruebaWeb(ComisionesController.class)
class DevolucionParaElReclamoPactoWebTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU30CotizarComision cU30CotizarComision;

    @MockitoBean
    private CU31DevengarComision cU31DevengarComision;

    @MockitoBean
    private CU33DevolverComision cU33DevolverComision;

    @MockitoBean
    private DevolucionParaElReclamo devoluciones;

    private static JsonNode interaccion(String id) throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        for (var i : JSON.readTree(p.resolve("contratos/pactos/cumplimiento-tarifas-devolucion-del-reclamo.json")
                        .toFile())
                .path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalArgumentException(id);
    }

    @Test
    @DisplayName("pacto · responde exactamente los ejemplos, con reclamo y sin él")
    void ejemplos() throws Exception {
        for (String cual : new String[] {"de-un-reclamo", "sin-reclamo"}) {
            var i = interaccion(cual);
            var e = i.at("/respuesta/ejemplo");
            when(devoluciones.ver(any()))
                    .thenReturn(new DevolucionParaElReclamo.Hallada(
                            UUID.fromString(e.path("devolucionId").asText()),
                            e.path("reclamoId").isNull()
                                    ? null
                                    : UUID.fromString(e.path("reclamoId").asText()),
                            UUID.fromString(e.path("usuarioId").asText()),
                            Dinero.de(e.at("/monto/monto").asText(), Moneda.BOB),
                            e.path("estado").asText()));
            var cuerpo = mvc.perform(get(i.at("/peticion/ruta").asText())
                            .with(Sesiones.como("BACKOFFICE", "SERVICIO_CUMPLIMIENTO")))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertThat(JSON.readTree(cuerpo)).isEqualTo(e);
        }
    }

    @Test
    @DisplayName("pacto · inexistente es 422 con su código, no 404")
    void inexistente() throws Exception {
        when(devoluciones.ver(any())).thenThrow(new ErrorDeNegocio(CodigoError.de(33, 5), "Esa devolucion no existe."));
        var i = interaccion("inexistente");
        mvc.perform(get(i.at("/peticion/ruta").asText()).with(Sesiones.como("BACKOFFICE", "SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo")
                        .value(i.at("/respuesta/ejemplo/codigo").asText()));
    }

    @Test
    @DisplayName("rechaza a cualquier otra identidad: otro servicio o quien autoriza reversos 403, sin token 401")
    void soloCumplimiento() throws Exception {
        String ruta = interaccion("otra-identidad").at("/peticion/ruta").asText();
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        for (String otra : new String[] {"SERVICIO_GARANTIA", "REVERSO_AUTORIZAR", "RECLAMO_ATENDER"}) {
            mvc.perform(get(ruta).with(Sesiones.como("BACKOFFICE", otra))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(devoluciones);
    }
}
