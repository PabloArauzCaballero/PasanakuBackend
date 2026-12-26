package bo.aportaya.grupos.web;

import static org.assertj.core.api.Assertions.assertThat;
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
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * CU-134 (D-6, D-10): la cuenta suspendida sigue pagando su cuota. Aportes pregunta aca con la sesion de quien paga: esa
 * lectura y la de sus propias participaciones, y ninguna otra de grupos, admiten la sesion restringida. El consumidor lo prueba {@code PagoConSaldoWebTest}.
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
class CuentaSuspendidaPagaWebTest {

    private static final UUID PARTICIPANTE = UUID.fromString("c1340000-0000-4000-8000-000000000001");
    private static final UUID PERIODO = UUID.fromString("c1340000-0000-4000-8000-000000000002");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RequestMappingHandlerMapping rutas;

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
    private RespuestasAOtrosServicios respuestas;

    @MockitoBean
    private IntegrantesDelGrupo integrantesDelGrupo;

    @MockitoBean
    private GruposDeBackoffice gruposDeBackoffice;

    @Test
    @DisplayName("CU-134 · correcto: con la sesion restringida se sabe si la cuota propia se puede pagar")
    void admisibilidadConSesionRestringida() throws Exception {
        when(consultas.admisibilidadDePago(eq(PARTICIPANTE), eq(PERIODO), any()))
                .thenReturn(new Consultas.Admisibilidad(true, true, Optional.empty(), Optional.empty()));
        mvc.perform(admisibilidad().with(Sesiones.restringida("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.esDelUsuario").value(true))
                .andExpect(jsonPath("$.periodoAbierto").value(true));
    }

    @Test
    @DisplayName("CU-134 · limite: la cuota de otro sigue diciendo que no es suya, sin nombrar el grupo")
    void ajena() throws Exception {
        when(consultas.admisibilidadDePago(eq(PARTICIPANTE), eq(PERIODO), any()))
                .thenReturn(new Consultas.Admisibilidad(false, true, Optional.empty(), Optional.empty()));
        mvc.perform(admisibilidad().with(Sesiones.restringida("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.esDelUsuario").value(false))
                .andExpect(jsonPath("$.grupoNombre").doesNotExist());
    }

    @Test
    @DisplayName("CU-134 · invalido: sin el rol, o sin sesion, la restriccion no abre nada")
    void sinPermiso() throws Exception {
        mvc.perform(admisibilidad().with(Sesiones.restringida(Sesiones.ROL_SIN_NADA)))
                .andExpect(status().isForbidden());
        mvc.perform(admisibilidad()).andExpect(status().isUnauthorized());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("CU-134 · una cuenta bajo medida solo llega a sus participaciones y a si puede pagar su cuota")
    void nadaMas() {
        assertThat(rutas.getHandlerMethods().values().stream()
                        .filter(m -> m.hasMethodAnnotation(PermitidoEnRestriccion.class)
                                || m.getBeanType().isAnnotationPresent(PermitidoEnRestriccion.class))
                        .map(HandlerMethod::getMethod)
                        .map(java.lang.reflect.Method::getName))
                .containsExactlyInAnyOrder("consultarAdmisibilidadDePago", "listarMisParticipaciones");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder admisibilidad() {
        return get("/grupos/obligaciones/admisibilidad")
                .param("participanteId", PARTICIPANTE.toString())
                .param("periodoId", PERIODO.toString());
    }
}
