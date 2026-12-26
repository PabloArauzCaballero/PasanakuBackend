package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * EJEC-19d · {@code GET /grupos/participantes/{id}/titular}: de que usuario es un participante, lo que pregunta
 * {@code garantia} para abrir el expediente automatico de CU-25. Productor del contrato; el consumidor es
 * {@code TitularDelParticipantePorHttp} en `garantia`. Solo con la identidad de servicio {@code SERVICIO_GARANTIA}
 * (regla 98.6): cualquier otra sesion recibe 403 y sin token 401, sin llegar a la consulta.
 *
 * <p>Tres niveles: correcto (200 con solo los dos ids), limite (participante inexistente: 404 sin cuerpo) e invalido
 * (otras identidades, sin token, id mal formado).
 */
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
class TitularDelParticipanteWebTest {

    private static final UUID PARTICIPANTE = UUID.fromString("e19d0000-0000-4000-8000-000000000001");
    private static final UUID USUARIO = UUID.fromString("e19d0000-0000-4000-8000-000000000002");
    private static final String RUTA = "/grupos/participantes/{id}/titular";

    @Autowired
    private MockMvc mvc;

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
    @DisplayName(
            "correcto · garantia con su identidad recibe 200 con solo participanteId y usuarioId (respuesta minima)")
    void garantia() throws Exception {
        when(consultas.usuarioDelParticipante(eq(PARTICIPANTE), any())).thenReturn(Optional.of(USUARIO));

        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.como("PARTICIPANTE", "SERVICIO_GARANTIA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participanteId").value(PARTICIPANTE.toString()))
                .andExpect(jsonPath("$.usuarioId").value(USUARIO.toString()))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("pacto · aportes, con su identidad de servicio, recibe exactamente el ejemplo de su pacto")
    void aportes() throws Exception {
        var p = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var i = json.readTree(p.resolve("contratos/pactos/aportes-grupos-titular-de-la-cuota.json")
                        .toFile())
                .path("interacciones")
                .path(0);
        when(consultas.usuarioDelParticipante(any(), any()))
                .thenReturn(Optional.of(
                        UUID.fromString(i.at("/respuesta/ejemplo/usuarioId").asText())));
        var cuerpo = mvc.perform(
                        get(i.at("/peticion/ruta").asText()).with(Sesiones.como("PARTICIPANTE", "SERVICIO_APORTES")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(json.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("limite · un participante que no existe es 404 sin cuerpo: no se inventa un titular")
    void inexistente() throws Exception {
        when(consultas.usuarioDelParticipante(eq(PARTICIPANTE), any())).thenReturn(Optional.empty());

        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.como("PARTICIPANTE", "SERVICIO_GARANTIA")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @ParameterizedTest(name = "invalido · {0} con {1} pregunta el titular: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, BILLETERA_VER",
        "ORGANIZADOR, BILLETERA_VER",
        "PARTICIPANTE, SERVICIO_GRUPOS",
        "PARTICIPANTE, SERVICIO_ENTREGAS",
        "OPERADOR, ENTREGA_EJECUTAR"
    })
    void soloGarantia(String rol, String permiso) throws Exception {
        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.como(rol, permiso))).andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("invalido · sin token 401; un id mal formado 400; ninguno llega a la consulta")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get(RUTA, PARTICIPANTE)).andExpect(status().isUnauthorized());
        mvc.perform(get("/grupos/participantes/no-es-un-uuid/titular")
                        .with(Sesiones.como("PARTICIPANTE", "SERVICIO_GARANTIA")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(consultas);
    }
}
