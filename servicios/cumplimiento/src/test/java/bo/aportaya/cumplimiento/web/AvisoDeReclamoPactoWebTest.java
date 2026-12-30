package bo.aportaya.cumplimiento.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52ResponderReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarEfectoDelReclamo;
import bo.aportaya.cumplimiento.aplicacion.DestinatarioDelAvisoDeReclamo;
import bo.aportaya.cumplimiento.dominio.DestinatarioDeReclamo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** La mitad PRODUCTORA de {@code cumplimiento-notificaciones-destinatario-de-reclamo} y su matriz negativa. */
@PruebaWeb(ReclamosController.class)
class AvisoDeReclamoPactoWebTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String RUTA = "/reclamos/para-avisar/{id}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DestinatarioDelAvisoDeReclamo destinatarios;

    @MockitoBean
    private ConsultarEfectoDelReclamo efecto;

    @MockitoBean
    private ConsultarBandejaDeReclamos bandeja;

    @MockitoBean
    private CU52AtenderReclamo cu52;

    @MockitoBean
    private CU52ResponderReclamo respuestas;

    private static JsonNode ejemplo() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return JSON.readTree(raiz.resolve("contratos/pactos/cumplimiento-notificaciones-destinatario-de-reclamo.json")
                        .toFile())
                .at("/interacciones/0/respuesta/ejemplo");
    }

    @Test
    @DisplayName("pacto: la cuenta de notificaciones recibe la persona y el codigo, y nada mas")
    void pacto() throws Exception {
        var ejemplo = ejemplo();
        UUID agregado = UUID.randomUUID();
        when(destinatarios.de(eq(agregado), eq(false), any(), any()))
                .thenReturn(Optional.of(new DestinatarioDeReclamo(
                        UUID.fromString(ejemplo.path("usuarioId").asText()),
                        ejemplo.path("codigo").asText())));

        String cuerpo = mvc.perform(
                        get(RUTA, agregado).param("tipo", "RECLAMO").with(Sesiones.como("SERVICIO_NOTIFICACIONES")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(JSON.readTree(cuerpo)).isEqualTo(ejemplo);
    }

    @Test
    @DisplayName("404 lo que no existe; 400 sin tipo o con otro")
    void invalido() throws Exception {
        var servicio = Sesiones.como("SERVICIO_NOTIFICACIONES");
        when(destinatarios.de(any(), anyBoolean(), any(), any())).thenReturn(Optional.empty());
        mvc.perform(get(RUTA, UUID.randomUUID()).param("tipo", "INSTANCIA").with(servicio))
                .andExpect(status().isNotFound());
        mvc.perform(get(RUTA, UUID.randomUUID()).with(servicio)).andExpect(status().isBadRequest());
        mvc.perform(get(RUTA, UUID.randomUUID()).param("tipo", "OTRO").with(servicio))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("403: el titular, el personal de reclamos, otro servicio y sin permisos; 401 sin token")
    void otrosNoLeen() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE"),
                Sesiones.como("BACKOFFICE", "RECLAMO_VER", "RECLAMO_ATENDER"),
                Sesiones.como("SERVICIO_APORTES"),
                Sesiones.sinPermisos())) {
            mvc.perform(get(RUTA, UUID.randomUUID()).param("tipo", "RECLAMO").with(sesion))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get(RUTA, UUID.randomUUID()).param("tipo", "RECLAMO")).andExpect(status().isUnauthorized());
        verifyNoInteractions(destinatarios);
    }
}
