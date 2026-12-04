package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.BuscarPorTelefono;
import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario;
import bo.aportaya.identidad.aplicacion.ComprobarVerificacionDeCorreo;
import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.ConsultarNivelKyc;
import bo.aportaya.identidad.aplicacion.ConsultarTitulares;
import bo.aportaya.identidad.aplicacion.EmitirTokenDeInvitacion;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCorreo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * H4.S3.M4 · las dos rutas internas que {@code kyc} le pide a identidad (AMB-F10, AMB-F5): solo la identidad de
 * servicio {@code SERVICIO_KYC} pasa. Sin token 401; cualquier otro rol —un operador con permisos de verificacion o de
 * datos sensibles, otro servicio, un participante— 403, y el caso de uso no se toca. Datos sinteticos.
 */
@PruebaWeb(
        value = UsuariosController.class,
        properties = {"aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion"})
class RutasParaKycWebTest {

    private static final UUID TITULAR = UUID.fromString("dddddddd-0000-4000-8000-0000000000a1");
    private static final UUID VERIFICACION = UUID.fromString("dddddddd-0000-4000-8000-0000000000a2");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsumirInvitacion consumirInvitacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ValidarTokenDeInvitacion validacionDeInvitacion;

    @MockitoBean
    private CU01RegistrarUsuario cu01;

    @MockitoBean
    private BuscarPorTelefono busqueda;

    @MockitoBean
    private EmitirTokenDeInvitacion tokens;

    @MockitoBean
    private SolicitarVerificacionCorreo solicitarCorreo;

    @MockitoBean
    private ConfirmarVerificacionCorreo confirmarCorreo;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ActivarRolOrganizador activarRolOrganizador;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarMiPerfil consultarMiPerfil;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EmitirTokenDeAlta tokenDeAlta;

    @MockitoBean
    private ConsultarTitulares titulares;

    @MockitoBean
    private ComprobarVerificacionDeCorreo comprobacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU07FotoDePerfil fotoDePerfil;

    @MockitoBean
    private ConsultarNivelKyc nivelesKyc;

    private static final List<RequestPostProcessor> AJENOS = List.of(
            Sesiones.como("ANALISTA_CUMPLIMIENTO", "VERIFICACION_RESOLVER", "DATOS_SENSIBLES_LEER"),
            Sesiones.como("SERVICIO_ENTREGAS", "DATOS_SENSIBLES_LEER"),
            Sesiones.como("SERVICIO_IDENTIDAD"),
            Sesiones.como("PARTICIPANTE", "BILLETERA_VER"));

    private MockHttpServletRequestBuilder titularesDe(UUID... ids) {
        StringBuilder lista = new StringBuilder();
        for (UUID id : ids) {
            lista.append(lista.isEmpty() ? "" : ",").append('"').append(id).append('"');
        }
        return post("/usuarios/titulares/consulta")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuarioIds\":[" + lista + "]}");
    }

    private MockHttpServletRequestBuilder comprobar(String correo) {
        return post("/usuarios/verificaciones/correo/{id}/comprobacion", VERIFICACION)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"" + correo + "\"}");
    }

    @Test
    @DisplayName("titulares · 200 para SERVICIO_KYC: nombre, apellido y contacto, y nada mas")
    void titularesParaKyc() throws Exception {
        when(titulares.ejecutar(any(), any(), any()))
                .thenReturn(List.of(new ConsultarTitulares.Titular(
                        TITULAR, "Ana", "Sintetica", "+59170000001", "ana@ejemplo.test")));

        mvc.perform(titularesDe(TITULAR).with(Sesiones.como("SERVICIO_KYC")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].usuarioId").value(TITULAR.toString()))
                .andExpect(jsonPath("$[0].nombres").value("Ana"))
                .andExpect(jsonPath("$[0].correo").value("ana@ejemplo.test"))
                .andExpect(jsonPath("$[0].documento").doesNotExist())
                .andExpect(jsonPath("$[0].estado").doesNotExist());
    }

    @Test
    @DisplayName("titulares · 401 sin token y 403 para todo rol que no sea SERVICIO_KYC, sin tocar el caso de uso")
    void titularesSoloParaKyc() throws Exception {
        mvc.perform(titularesDe(TITULAR)).andExpect(status().isUnauthorized());
        for (RequestPostProcessor ajeno : AJENOS) {
            mvc.perform(titularesDe(TITULAR).with(ajeno)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(titulares);
    }

    @Test
    @DisplayName("titulares · 400: lista vacia, un id que no es UUID o un campo de mas no llegan al caso de uso")
    void titularesMalFormados() throws Exception {
        var kyc = Sesiones.como("SERVICIO_KYC");
        mvc.perform(titularesDe().with(kyc)).andExpect(status().isBadRequest());
        mvc.perform(post("/usuarios/titulares/consulta")
                        .with(kyc)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuarioIds\":[\"no-es-uuid\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/usuarios/titulares/consulta")
                        .with(kyc)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuarioIds\":[\"" + TITULAR + "\"],\"todos\":true}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(titulares);
    }

    @Test
    @DisplayName("comprobacion · 204 para SERVICIO_KYC con un correo ya confirmado")
    void comprobacionConfirmada() throws Exception {
        mvc.perform(comprobar("ana@ejemplo.test").with(Sesiones.como("SERVICIO_KYC")))
                .andExpect(status().isNoContent());
        verify(comprobacion).ejecutar(eq(VERIFICACION), eq("ana@ejemplo.test"), any());
    }

    @Test
    @DisplayName("comprobacion · 422 AP-CU01-09 si no esta confirmada o es de otro correo")
    void comprobacionRechazada() throws Exception {
        doThrow(new ErrorDeNegocio(CodigoError.de(1, 9), "La verificacion no corresponde a un correo confirmado."))
                .when(comprobacion)
                .ejecutar(any(), any(), any());

        mvc.perform(comprobar("otro@ejemplo.test").with(Sesiones.como("SERVICIO_KYC")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-09"));
    }

    @Test
    @DisplayName("comprobacion · 401 sin token y 403 para todo rol que no sea SERVICIO_KYC")
    void comprobacionSoloParaKyc() throws Exception {
        mvc.perform(comprobar("ana@ejemplo.test")).andExpect(status().isUnauthorized());
        for (RequestPostProcessor ajeno : AJENOS) {
            mvc.perform(comprobar("ana@ejemplo.test").with(ajeno)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(comprobacion);
    }
}
