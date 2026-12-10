package bo.aportaya.organizador.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.organizador.aplicacion.CU93SancionarOrganizador;
import bo.aportaya.organizador.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H1.S1.M5 (D25, organizador 2.1.0): la postulacion, la habilitacion (basica y profesional), el contrato de organizador
 * y la evaluacion de desempeno (CU-90, CU-91, CU-92) estan retirados. Las 17 operaciones (15 rutas) responden
 * {@code 410 Gone} con su codigo ({@code AP-CU90-08}, {@code AP-CU91-07}, {@code AP-CU92-06}) y no llaman a ningun caso de
 * uso; sin sesion responden 401 y sin el permiso 403, como cualquier ruta protegida.
 *
 * <p>Una prueba de RETIRO: no verifica que CU-93 funcione (eso es {@code OrganizadorSancionesWebTest}), verifica que
 * lo retirado no se pueda resucitar por un controlador olvidado ni responda otra cosa que 410.
 */
@PruebaWeb(OrganizadoresController.class)
class OrganizadorFueraDelContratoWebTest {

    private static final String ID = "b8000000-0000-4000-8000-000000000001";
    private static final String CLAVE = "b8000000-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU93SancionarOrganizador cu93;

    @MockitoBean
    private ReclamosEnCurso reclamos;

    static Stream<Arguments> retiradas() {
        return Stream.of(
                Arguments.of(
                        "consultarHabilitacionPersonal",
                        HttpMethod.GET,
                        "/organizadores/usuarios/" + ID + "/habilitacion"),
                Arguments.of("consultarHabilitacionBasica", HttpMethod.GET, "/organizadores/yo/habilitacion-basica"),
                Arguments.of("aceptarHabilitacionBasica", HttpMethod.POST, "/organizadores/yo/habilitacion-basica"),
                Arguments.of(
                        "firmarHabilitacionBasica", HttpMethod.POST, "/organizadores/yo/habilitacion-basica/firma"),
                Arguments.of("postularOrganizador", HttpMethod.POST, "/organizadores/postulaciones"),
                Arguments.of("listarBandejaDeHabilitaciones", HttpMethod.GET, "/organizadores/postulaciones/bandeja"),
                Arguments.of("consultarMiExpedienteDeHabilitacion", HttpMethod.GET, "/organizadores/postulaciones/mia"),
                Arguments.of(
                        "consultarExpedienteDeHabilitacion",
                        HttpMethod.GET,
                        "/organizadores/postulaciones/" + ID + "/expediente"),
                Arguments.of(
                        "resolverHabilitacion", HttpMethod.POST, "/organizadores/postulaciones/" + ID + "/resolucion"),
                Arguments.of(
                        "revisarHabilitacion", HttpMethod.POST, "/organizadores/postulaciones/" + ID + "/revision"),
                Arguments.of(
                        "aprobarPostulacion", HttpMethod.POST, "/organizadores/postulaciones/" + ID + "/aprobacion"),
                Arguments.of("consultarHabilitacion", HttpMethod.GET, "/organizadores/" + ID + "/habilitacion"),
                Arguments.of("habilitarOrganizador", HttpMethod.POST, "/organizadores/" + ID + "/habilitacion"),
                Arguments.of("emitirContrato", HttpMethod.POST, "/organizadores/" + ID + "/contratos"),
                Arguments.of("firmarContrato", HttpMethod.POST, "/organizadores/contratos/" + ID + "/firma"),
                Arguments.of("rescindirContrato", HttpMethod.POST, "/organizadores/contratos/" + ID + "/rescision"),
                Arguments.of("evaluarDesempeno", HttpMethod.POST, "/organizadores/" + ID + "/evaluaciones"));
    }

    @ParameterizedTest(name = "{0} · 410, la operacion se retiro")
    @MethodSource("retiradas")
    void retirada(String operacion, HttpMethod metodo, String ruta) throws Exception {
        mvc.perform(request(metodo, ruta)
                        .with(Sesiones.como(
                                "ADMIN", "ADMIN_PLATAFORMA", "PARTICIPANTE", "GRUPO_CREAR", "GRUPO_ADMINISTRAR"))
                        .header("Idempotency-Key", "b8000000-0000-4000-8000-0000000000ff")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value(codigoEsperado(operacion)));
        verifyNoInteractions(cu93, reclamos);
    }

    private static String codigoEsperado(String operacion) {
        return switch (operacion) {
            case "emitirContrato", "firmarContrato", "rescindirContrato" -> "AP-CU91-07";
            case "evaluarDesempeno" -> "AP-CU92-06";
            default -> "AP-CU90-08";
        };
    }

    @ParameterizedTest(name = "{0} · sin sesion, 401")
    @MethodSource("retiradas")
    void sinSesion(String operacion, HttpMethod metodo, String ruta) throws Exception {
        mvc.perform(request(metodo, ruta)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Sin el permiso de la operacion, 403: el retiro no se le cuenta a quien ni siquiera podia llamarla. Una peticion
     * literal por operacion (y no la parametrizada de arriba) para que la matriz negativa de autorizacion vea cada ruta
     * pedida con su rechazo.
     */
    @Test
    @DisplayName("Sin el permiso, 403 y no se entera del retiro: las 17 operaciones")
    void sinPermisoNoSeEnteraDelRetiro() throws Exception {
        var sinPermiso = Sesiones.como("NADIE");
        mvc.perform(get("/organizadores/usuarios/" + ID + "/habilitacion")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/organizadores/yo/habilitacion-basica")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/yo/habilitacion-basica")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/yo/habilitacion-basica/firma")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/postulaciones")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/organizadores/postulaciones/bandeja")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/organizadores/postulaciones/mia")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/organizadores/postulaciones/" + ID + "/expediente")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/postulaciones/" + ID + "/resolucion")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/postulaciones/" + ID + "/revision")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/postulaciones/" + ID + "/aprobacion")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/organizadores/" + ID + "/habilitacion")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/" + ID + "/habilitacion")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/" + ID + "/contratos")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/contratos/" + ID + "/firma")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/contratos/" + ID + "/rescision")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/organizadores/" + ID + "/evaluaciones")
                        .with(sinPermiso)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu93, reclamos);
    }

    /** H2.S1.M6 (organizador 3.0.0): la lectura de servicio para `publicidad` salio del contrato; la ruta ya no existe. */
    @Test
    @DisplayName(
            "consultarEstadoDeOrganizador · 404, la ruta ya no existe ni para la identidad de servicio de publicidad")
    void estadoDeOrganizadorYaNoExiste() throws Exception {
        mvc.perform(get("/organizadores/" + ID + "/estado").with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotFound());
        verifyNoInteractions(cu93, reclamos);
    }
}
