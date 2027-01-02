package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.ConsultarDestinatariosDeAvisos;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.DestinatariosDeAvisos;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** D-16 · {@code GET /grupos/{grupoId}/destinatarios-de-avisos}: lado productor del pacto con notificaciones. */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
@MockitoBean(types = bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo.class)
@org.springframework.context.annotation.Import(RespuestasAOtrosServicios.class)
class DestinatariosDeAvisosWebTest {

    private static final UUID GRUPO = UUID.fromString("e0000000-0000-4000-8000-000000000001");
    private static final String RUTA = "/grupos/{id}/destinatarios-de-avisos";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarDestinatariosDeAvisos destinatarios;

    @MockitoBean
    private CanjearInvitacion canjearInvitacion;

    @MockitoBean
    private CU20CrearGrupo cu20;

    @MockitoBean
    private CU59CalcularPlazo cu59;

    @MockitoBean
    private CU64TraspasarCupo cu64;

    @MockitoBean
    private CU65Retirarse cu65;

    @MockitoBean
    private CU68Postular cu68;

    @MockitoBean
    private CU68AceptarIngreso cu68Decision;

    @MockitoBean
    private InvitacionesWeb invitaciones;

    @MockitoBean
    private AdmisionDelGrupo admision;

    @MockitoBean
    private CU69Invitar cu69;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @MockitoBean
    private IntegrantesDelGrupo integrantesDelGrupo;

    @MockitoBean
    private GruposDeBackoffice gruposDeBackoffice;

    @Test
    @DisplayName("pacto · notificaciones, con su identidad, recibe exactamente el ejemplo de su pacto")
    void pacto() throws Exception {
        var p = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var i = json.readTree(p.resolve("contratos/pactos/grupos-notificaciones-destinatarios-consulta.json")
                        .toFile())
                .path("interacciones")
                .path(0);
        var e = i.at("/respuesta/ejemplo");
        var integrantes = new java.util.ArrayList<DestinatariosDeAvisos.Integrante>();
        e.path("integrantes")
                .forEach(x -> integrantes.add(new DestinatariosDeAvisos.Integrante(
                        UUID.fromString(x.path("participanteId").asText()),
                        UUID.fromString(x.path("usuarioId").asText()),
                        x.path("turno").asInt(),
                        LocalDate.parse(x.path("fechaTurno").asText()))));
        when(destinatarios.de(eq(GRUPO), any()))
                .thenReturn(Optional.of(new DestinatariosDeAvisos(
                        GRUPO,
                        e.path("nombre").asText(),
                        e.path("cuposTotales").asInt(),
                        LocalDate.parse(e.path("fechaSorteo").asText()),
                        integrantes,
                        e.path("cancelado").asBoolean())));

        var cuerpo = mvc.perform(get(RUTA, GRUPO).with(Sesiones.como("PARTICIPANTE", "SERVICIO_NOTIFICACIONES")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(json.readTree(cuerpo)).isEqualTo(e);
    }

    @Test
    @DisplayName("limite · un grupo que no existe: 404 sin cuerpo")
    void inexistente() throws Exception {
        when(destinatarios.de(any(), any())).thenReturn(Optional.empty());

        mvc.perform(get(RUTA, GRUPO).with(Sesiones.como("PARTICIPANTE", "SERVICIO_NOTIFICACIONES")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @ParameterizedTest(name = "invalido · {0} con {1}: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, BILLETERA_VER",
        "ORGANIZADOR, GRUPO_ADMINISTRAR",
        "PARTICIPANTE, SERVICIO_APORTES",
        "OPERADOR, COBRANZA_GESTIONAR"
    })
    void soloNotificaciones(String rol, String permiso) throws Exception {
        mvc.perform(get(RUTA, GRUPO).with(Sesiones.como(rol, permiso))).andExpect(status().isForbidden());
        verifyNoInteractions(destinatarios);
    }

    @Test
    @DisplayName("invalido · sin token: 401")
    void sinToken() throws Exception {
        mvc.perform(get(RUTA, GRUPO)).andExpect(status().isUnauthorized());
        verifyNoInteractions(destinatarios);
    }
}
