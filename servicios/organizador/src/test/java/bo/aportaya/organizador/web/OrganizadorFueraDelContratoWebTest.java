package bo.aportaya.organizador.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.organizador.aplicacion.CU93SancionarOrganizador;
import bo.aportaya.organizador.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S1.M6 (D25, organizador 2.0.0): la postulacion, la habilitacion (basica y profesional), el contrato de organizador
 * y la evaluacion de desempeno (CU-90, CU-91, CU-92) salieron del contrato. Las 17 operaciones (15 rutas) ya no existen: con sesion y
 * permiso responden 404 y no llaman a ningun caso de uso; sin sesion responden 401 como cualquier ruta protegida.
 *
 * <p>Una prueba de AUSENCIA: no verifica que CU-93 funcione (eso es {@code OrganizadorSancionesWebTest}), verifica que
 * lo retirado no se pueda resucitar por un controlador olvidado.
 */
@PruebaWeb(OrganizadoresController.class)
class OrganizadorFueraDelContratoWebTest {

    private static final String ID = "b8000000-0000-4000-8000-000000000001";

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

    @ParameterizedTest(name = "{0} · 404, la ruta ya no existe")
    @MethodSource("retiradas")
    void retirada(String operacion, HttpMethod metodo, String ruta) throws Exception {
        mvc.perform(request(metodo, ruta)
                        .with(Sesiones.como("ADMIN", "ADMIN_PLATAFORMA", "PARTICIPANTE", "GRUPO_CREAR"))
                        .header("Idempotency-Key", "b8000000-0000-4000-8000-0000000000ff")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(cu93, reclamos);
    }

    @ParameterizedTest(name = "{0} · sin sesion no se entera de que existio")
    @MethodSource("retiradas")
    void sinSesion(String operacion, HttpMethod metodo, String ruta) throws Exception {
        mvc.perform(request(metodo, ruta)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
