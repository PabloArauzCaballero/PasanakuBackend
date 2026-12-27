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
 * Condicion 105 · {@code GET /grupos/{grupoId}/personas/{usuarioId}/pertenencia}: si una persona es de un grupo, lo que
 * pregunta {@code nucleo-financiero} antes de reversar o levantar un bloqueo. Productor del contrato; el consumidor es
 * {@code PertenenciaAGruposPorHttp}. Solo con {@code SERVICIO_NUCLEO_FINANCIERO} (regla 98.6).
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
class PertenenciaAlGrupoWebTest {

    private static final UUID GRUPO = UUID.fromString("e19d0000-0000-4000-8000-000000000001");
    private static final UUID USUARIO = UUID.fromString("e19d0000-0000-4000-8000-000000000002");
    private static final String RUTA = "/grupos/{grupo}/personas/{persona}/pertenencia";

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

    @ParameterizedTest(name = "correcto · pertenece={0}: 200 con solo los dos ids y la respuesta")
    @CsvSource({"true", "false"})
    void nucleo(boolean pertenece) throws Exception {
        when(consultas.pertenece(eq(GRUPO), eq(USUARIO), any())).thenReturn(Optional.of(pertenece));

        mvc.perform(get(RUTA, GRUPO, USUARIO).with(Sesiones.como("PARTICIPANTE", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grupoId").value(GRUPO.toString()))
                .andExpect(jsonPath("$.usuarioId").value(USUARIO.toString()))
                .andExpect(jsonPath("$.pertenece").value(pertenece))
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    @DisplayName("limite · un grupo que no existe es 404 sin cuerpo: no se contesta «no pertenece»")
    void inexistente() throws Exception {
        when(consultas.pertenece(eq(GRUPO), eq(USUARIO), any())).thenReturn(Optional.empty());

        mvc.perform(get(RUTA, GRUPO, USUARIO).with(Sesiones.como("PARTICIPANTE", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @ParameterizedTest(name = "invalido · {0} con {1} pregunta quien es de un grupo: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, BILLETERA_VER",
        "ORGANIZADOR, BILLETERA_VER",
        "PARTICIPANTE, SERVICIO_GARANTIA",
        "BACKOFFICE, REVERSO_AUTORIZAR"
    })
    void soloNucleo(String rol, String permiso) throws Exception {
        mvc.perform(get(RUTA, GRUPO, USUARIO).with(Sesiones.como(rol, permiso))).andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("invalido · sin token 401; un id mal formado 400; ninguno llega a la consulta")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get(RUTA, GRUPO, USUARIO)).andExpect(status().isUnauthorized());
        mvc.perform(get(RUTA, GRUPO, "no-es-un-uuid").with(Sesiones.como("PARTICIPANTE", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(consultas);
    }
}
