package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.BuscarPorTelefono;
import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario;
import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.ConsultarNivelKyc;
import bo.aportaya.identidad.aplicacion.EmitirTokenDeInvitacion;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCorreo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** El contrato HTTP del codigo del celular por WhatsApp (ADR-100): publico, cerrado a campos de mas y sin enumerar. */
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
class UsuariosVerificacionCelularWebTest {

    private static final String CLAVE = "dddddddd-0000-4000-8000-0000000000ff";
    private static final String VERIFICACION = "dddddddd-0000-4000-8000-000000000003";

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

    // H4.S3.M4: el alta firma el token de las fotos (AMB-F4) y kyc le pide a identidad titulares y la comprobacion del
    // correo. Sin doblarlos el contexto no levanta.
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EmitirTokenDeAlta tokenDeAlta;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarTitulares consultarTitulares;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarNombreDelTitular nombreDelTitular;

    @MockitoBean
    private OperadorQueOrigina operadorQueOrigina;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ComprobarVerificacionDeCorreo comprobarCorreo;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU07FotoDePerfil fotoDePerfil;

    @MockitoBean
    private ConsultarNivelKyc nivelesKyc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.SolicitarVerificacionCelular solicitarCelular;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCelular confirmarCelular;

    @MockitoBean
    private bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp whatsApp;

    @Test
    @DisplayName("Dado el interruptor · Cuando se preguntan los canales · Entonces WhatsApp solo aparece encendido")
    void losCanalesSalenDelServidor() throws Exception {
        mvc.perform(get("/usuarios/verificaciones/canales"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canales.length()").value(1))
                .andExpect(jsonPath("$.canales[0]").value("CORREO"));
        when(whatsApp.habilitado()).thenReturn(true);
        mvc.perform(get("/usuarios/verificaciones/canales"))
                .andExpect(jsonPath("$.canales[1]").value("WHATSAPP"));
    }

    @Test
    @DisplayName("Dado un celular valido y sin sesion · Cuando pide el codigo · Entonces 202 sin numero ni codigo")
    void pedirElCodigo() throws Exception {
        when(solicitarCelular.ejecutar(any(), any(), any(), any(), any()))
                .thenReturn(new bo.aportaya.identidad.aplicacion.SolicitarVerificacionCelular.Resultado(
                        UUID.fromString(VERIFICACION),
                        "+591 ******00",
                        OffsetDateTime.parse("2026-10-07T20:10:00Z"),
                        60));

        mvc.perform(post("/usuarios/verificaciones/telefono")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefonoE164\":\"+59100000000\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.verificacionId").value(VERIFICACION))
                .andExpect(jsonPath("$.reenviarEnSegundos").value(60))
                .andExpect(content()
                        .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("59100000000"))));
    }

    @ParameterizedTest(name = "400 · {0}")
    @CsvSource({
        "'numero sin prefijo', '{\"telefonoE164\":\"70000000\"}'",
        "'numero de otro pais', '{\"telefonoE164\":\"+5491100000000\"}'",
        "'campo de mas', '{\"telefonoE164\":\"+59100000000\",\"usuarioId\":\"x\"}'",
        "'sin numero', '{}'"
    })
    @DisplayName("Dado un pedido fuera del contrato · Cuando pide el codigo · Entonces 400 y no sale nada")
    void pedidoInvalido(String caso, String cuerpo) throws Exception {
        mvc.perform(post("/usuarios/verificaciones/telefono")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(solicitarCelular);
    }

    @Test
    @DisplayName("Dado el codigo escrito · Cuando se confirma · Entonces 200, y con letras 400")
    void confirmarElCodigo() throws Exception {
        mvc.perform(post("/usuarios/verificaciones/telefono/{id}/confirmacion", VERIFICACION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefonoE164\":\"+59100000000\",\"codigo\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificada").value(true));
        mvc.perform(post("/usuarios/verificaciones/telefono/{id}/confirmacion", VERIFICACION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefonoE164\":\"+59100000000\",\"codigo\":\"abcdef\"}"))
                .andExpect(status().isBadRequest());
    }
}
