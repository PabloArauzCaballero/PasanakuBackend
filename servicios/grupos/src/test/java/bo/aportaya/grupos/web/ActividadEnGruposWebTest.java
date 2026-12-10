package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H1.S2.M3 · {@code GET /grupos/participantes/{usuarioId}/actividad} (CU-16): si una persona participa hoy de un grupo
 * activo. Es un dato de la persona: la contesta a su titular y al backoffice con {@code BILLETERA_VER_TERCEROS}; otra
 * sesion recibe 403 sin que se lea nada (BOLA). Tres niveles: correcto (el propio titular; backoffice delegado),
 * limite (cero grupos) e invalido (otra persona, sin permiso de terceros; sin token).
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
class ActividadEnGruposWebTest {

    private static final String RUTA = "/grupos/participantes/{id}/actividad";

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
    @DisplayName("correcto · el propio titular pregunta por si mismo: 200 con el conteo")
    void propio() throws Exception {
        when(consultas.gruposActivosDe(eq(Sesiones.USUARIO), any())).thenReturn(2);

        mvc.perform(get(RUTA, Sesiones.USUARIO).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gruposActivos").value(2));
    }

    @Test
    @DisplayName("limite · cero grupos activos es 200 con 0, no un error")
    void ceroGrupos() throws Exception {
        when(consultas.gruposActivosDe(eq(Sesiones.USUARIO), any())).thenReturn(0);

        mvc.perform(get(RUTA, Sesiones.USUARIO).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gruposActivos").value(0));
    }

    @Test
    @DisplayName("correcto · el backoffice con BILLETERA_VER_TERCEROS pregunta por otra persona: 200")
    void delegado() throws Exception {
        when(consultas.gruposActivosDe(eq(Sesiones.OTRO_USUARIO), any())).thenReturn(1);

        mvc.perform(get(RUTA, Sesiones.OTRO_USUARIO).with(Sesiones.como("SOPORTE", "BILLETERA_VER_TERCEROS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gruposActivos").value(1));
    }

    @Test
    @DisplayName("invalido · BOLA: un participante que pregunta por OTRA persona recibe 403 y no se lee nada")
    void ajeno() throws Exception {
        mvc.perform(get(RUTA, Sesiones.OTRO_USUARIO).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("invalido · sin token 401; sin ningun permiso de billetera 403")
    void sinSesionOSinPermiso() throws Exception {
        mvc.perform(get(RUTA, Sesiones.USUARIO)).andExpect(status().isUnauthorized());
        mvc.perform(get(RUTA, Sesiones.USUARIO).with(Sesiones.como("PARTICIPANTE", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }
}
