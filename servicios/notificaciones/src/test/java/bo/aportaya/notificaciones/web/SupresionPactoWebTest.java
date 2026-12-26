package bo.aportaya.notificaciones.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.notificaciones.aplicacion.CU82ProcesarRespuesta;
import bo.aportaya.notificaciones.aplicacion.ConsultarSupresion;
import bo.aportaya.notificaciones.aplicacion.SolicitarAviso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Pacto con {@code grupos} (CU-69), LADO PRODUCTOR: el controlador REAL, con la guardia encendida, contesta lo que dice {@code
 * contratos/pactos/grupos-notificaciones-supresion.json}. Datos sinteticos.
 */
@PruebaWeb(NotificacionesController.class)
class SupresionPactoWebTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/grupos-notificaciones-supresion.json";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.RevisarPlantillas revisarPlantillas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria estadoDeLaMensajeria;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria altaDeProveedor;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores operacionDeProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GobernarProveedores gobernarProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.VigilarAlarmas vigilarAlarmas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarCanalPush gestionarCanalPush;

    @MockitoBean
    private SolicitarAviso avisos;

    @MockitoBean
    private ConsultarSupresion supresiones;

    @MockitoBean
    private CU82ProcesarRespuesta cu82;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarMensajeria consultarMensajeria;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos gestionarAvisosInternos;

    @Test
    @DisplayName("pacto · cada interaccion recibe el estado y los campos pactados: 200 al servicio, 403 a la persona")
    void contestaLoPactado() throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) p = p.getParent();
        assertThat(p).as("no se encontro " + PACTO).isNotNull();
        JsonNode pacto = JSON.readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
        assertThat(pacto.path("interacciones")).hasSize(2);

        for (JsonNode i : pacto.path("interacciones")) {
            var pedida = i.path("peticion");
            var identidad =
                    pacto.path("identidades").path(pedida.path("identidad").asText());
            var permisos = new ArrayList<String>();
            identidad.path("permisos").forEach(x -> permisos.add(x.asText()));

            var cuerpo = JSON.readTree(mvc.perform(post(pedida.path("ruta").asText())
                            .with(Sesiones.como(identidad.path("rol").asText(), permisos.toArray(String[]::new)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(pedida.path("cuerpo").toString()))
                    .andExpect(status().is(i.path("respuesta").path("estado").asInt()))
                    .andReturn()
                    .getResponse()
                    .getContentAsString());

            i.path("respuesta").path("campos").forEach(c -> assertThat(cuerpo.has(c.asText()))
                    .as(i.path("id").asText() + " trae " + c.asText())
                    .isTrue());
        }
    }
}
