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
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
class RutasParaKycWebTest {

    private static final UUID TITULAR = UUID.fromString("dddddddd-0000-4000-8000-0000000000a1");
    private static final UUID VERIFICACION = UUID.fromString("dddddddd-0000-4000-8000-0000000000a2");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarPersonasParaCribado personasParaCribado;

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
    private bo.aportaya.identidad.aplicacion.ConsultarMiPerfil consultarMiPerfil;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EmitirTokenDeAlta tokenDeAlta;

    @MockitoBean
    private ConsultarTitulares titulares;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarNombreDelTitular nombreDelTitular;

    /** Lo criptografico del Token-Del-Operador lo prueba {@link OperadorQueOriginaTest}; aca, su doble. */
    @MockitoBean
    private OperadorQueOrigina operador;

    private static final String TOKEN_DEL_OPERADOR = "token-del-operador-sintetico";
    private static final bo.aportaya.plataforma.dominio.ContextoSesion OPERADOR =
            bo.aportaya.plataforma.dominio.ContextoSesion.de(
                    UUID.fromString("dddddddd-0000-4000-8000-0000000000a3"),
                    "BACKOFFICE",
                    new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));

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
                .header("Token-Del-Operador", TOKEN_DEL_OPERADOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuarioIds\":[" + lista + "]}");
    }

    private MockHttpServletRequestBuilder comprobar(String correo) {
        return post("/usuarios/verificaciones/correo/{id}/comprobacion", VERIFICACION)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"correo\":\"" + correo + "\"}");
    }

    @Test
    @DisplayName("titulares · 200 para SERVICIO_KYC: nombre, apellido y contacto, y nada mas; el rastro va a nombre del"
            + " operador del Token-Del-Operador (P-F6-2)")
    void titularesParaKyc() throws Exception {
        when(operador.de(TOKEN_DEL_OPERADOR)).thenReturn(OPERADOR);
        when(titulares.ejecutar(any(), any(), eq(OPERADOR)))
                .thenReturn(List.of(new ConsultarTitulares.Titular(
                        TITULAR,
                        "Ana",
                        "Sintetica",
                        "+59170000001",
                        "ana@ejemplo.test",
                        java.time.LocalDate.of(1990, 5, 20),
                        36)));

        mvc.perform(titularesDe(TITULAR).with(Sesiones.como("SERVICIO_KYC")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].usuarioId").value(TITULAR.toString()))
                .andExpect(jsonPath("$[0].nombres").value("Ana"))
                .andExpect(jsonPath("$[0].correo").value("ana@ejemplo.test"))
                .andExpect(jsonPath("$[0].documento").doesNotExist())
                .andExpect(jsonPath("$[0].estado").doesNotExist());
        verify(titulares).ejecutar(eq(List.of(TITULAR)), any(), eq(OPERADOR));
    }

    @Test
    @DisplayName(
            "titulares · P-F6-2 invalido: sin Token-Del-Operador 400 AP-VAL-02; con uno que no acredita a nadie 403"
                    + " AP-SEG-01; en los dos, el caso de uso no se toca")
    void titularesSinOperador() throws Exception {
        var kyc = Sesiones.como("SERVICIO_KYC");
        mvc.perform(post("/usuarios/titulares/consulta")
                        .with(kyc)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuarioIds\":[\"" + TITULAR + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));

        when(operador.de(TOKEN_DEL_OPERADOR))
                .thenThrow(new org.springframework.security.access.AccessDeniedException("operador no acreditado"));
        mvc.perform(titularesDe(TITULAR).with(kyc))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));

        verifyNoInteractions(titulares);
    }

    @Test
    @DisplayName("titulares · 401 sin token y 403 para todo rol que no sea SERVICIO_KYC, sin tocar el caso de uso")
    void titularesSoloParaKyc() throws Exception {
        mvc.perform(titularesDe(TITULAR)).andExpect(status().isUnauthorized());
        for (RequestPostProcessor ajeno : AJENOS) {
            mvc.perform(titularesDe(TITULAR).with(ajeno)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(titulares, operador);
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

    private MockHttpServletRequestBuilder nombreDe(String cuerpo) {
        return post("/usuarios/titulares/nombre")
                .header("Token-Del-Operador", TOKEN_DEL_OPERADOR)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("nombre (CU-15) · 200 para SERVICIO_NUCLEO_FINANCIERO: el nombre y nada mas; 404 si no hay cuenta")
    void nombreParaElExtracto() throws Exception {
        var nucleo = Sesiones.como("SERVICIO_NUCLEO_FINANCIERO");
        String cuerpo = "{\"usuarioId\":\"" + TITULAR + "\"}";
        when(operador.de(TOKEN_DEL_OPERADOR)).thenReturn(OPERADOR);
        when(nombreDelTitular.ejecutar(eq(TITULAR), any(), eq(OPERADOR)))
                .thenReturn(java.util.Optional.of("Ana Sintetica"))
                .thenReturn(java.util.Optional.empty());

        mvc.perform(nombreDe(cuerpo).with(nucleo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$.nombreCompleto").value("Ana Sintetica"));
        mvc.perform(nombreDe(cuerpo).with(nucleo)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("nombre (CU-15) · 401 sin token, 403 para cualquier otro rol (kyc incluido) y 400 mal formado")
    void nombreSoloParaNucleo() throws Exception {
        String cuerpo = "{\"usuarioId\":\"" + TITULAR + "\"}";
        mvc.perform(nombreDe(cuerpo)).andExpect(status().isUnauthorized());
        for (RequestPostProcessor ajeno : AJENOS) {
            mvc.perform(nombreDe(cuerpo).with(ajeno)).andExpect(status().isForbidden());
        }
        mvc.perform(nombreDe(cuerpo).with(Sesiones.como("SERVICIO_KYC"))).andExpect(status().isForbidden());
        for (String malo : List.of("{}", "{\"usuarioId\":\"no\"}", cuerpo.replace("}", ",\"todo\":true}"))) {
            mvc.perform(nombreDe(malo).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(nombreDelTitular, operador);
    }
}
