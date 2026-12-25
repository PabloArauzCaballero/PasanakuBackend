package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-09 · lo que {@code consultarAdmisibilidadDePago} contesta en {@code participaDesde}: la fecha en UTC al titular y ningun
 * campo a quien no lo es. Productor del contrato; el consumidor es {@code aportes}.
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
class AdmisibilidadParticipaDesdeWebTest {

    private static final String RUTA = "/grupos/obligaciones/admisibilidad";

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

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder pregunta() {
        return get(RUTA)
                .param("participanteId", UUID.randomUUID().toString())
                .param("periodoId", UUID.randomUUID().toString());
    }

    @Test
    @DisplayName("limite · el titular recibe desde cuando participa, en UTC; quien no lo es, ningun campo de mas")
    void participaDesde() throws Exception {
        var desde = java.time.OffsetDateTime.parse("2026-12-24T23:59:59.123456Z");
        when(consultas.admisibilidadDePago(any(), any(), any()))
                .thenReturn(new Consultas.Admisibilidad(true, true, Optional.empty(), Optional.of(desde)))
                .thenReturn(new Consultas.Admisibilidad(false, true, Optional.empty(), Optional.empty()));
        mvc.perform(pregunta().with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participaDesde").value("2026-12-24T23:59:59.123456Z"));
        mvc.perform(pregunta().with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.esDelUsuario").value(false))
                .andExpect(jsonPath("$.participaDesde").doesNotExist());
    }

    @Test
    @DisplayName("invalido · sin token 401 y con otro permiso 403: no se consulta nada")
    void sinPermiso() throws Exception {
        mvc.perform(pregunta()).andExpect(status().isUnauthorized());
        mvc.perform(pregunta().with(Sesiones.como("OPERADOR", "SERVICIO_GARANTIA")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }
}
