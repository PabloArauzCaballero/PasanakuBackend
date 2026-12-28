package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.GuardarBorradorOnboarding;
import bo.aportaya.kyc.aplicacion.VerificarTitularidad;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * {@code POST /usuarios/{id}/titularidad/verificacion} y {@code PUT /usuarios/verificaciones/correo/{id}/borrador}:
 * la matriz de autorizacion negativa, la respuesta minima y el error del contrato cuando identidad no esta.
 *
 * <p>H4.S3.M4: reune los casos de kyc que en identidad vivian en {@code UsuariosAutorizacionNegativaWebTest}
 * ({@code titularidadSoloParaQuienLeeDatosSensibles}, {@code servicioDeEntregasVerificaSoloSiONo},
 * {@code rechazaATodoLoQueNoSeaEntregas}), {@code UsuariosConsultasSensiblesWebTest} ({@code verificarTitularidad},
 * {@code documentoDemasiadoCorto}) y {@code UsuariosVerificacionCorreoWebTest} ({@code guardarBorrador}), con los mismos
 * nombres y aserciones. Se suma AP-CU01-13: si identidad no responde, 422 con su codigo y nunca un 500.
 */
@ConDoblesDeUsuariosApi
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
class UsuariosTitularidadWebTest {

    private static final UUID USUARIO = UUID.fromString("dddddddd-0000-4000-8000-0000000000a1");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private VerificarTitularidad titularidad;

    @Autowired
    private GuardarBorradorOnboarding guardarBorrador;

    @Test
    @DisplayName("rechaza: verificar la titularidad (nombre y documento) exige DATOS_SENSIBLES_LEER")
    void titularidadSoloParaQuienLeeDatosSensibles() throws Exception {
        String cuerpo = "{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"1234567\"}";
        mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        for (RequestPostProcessor sesion : new RequestPostProcessor[] {
            Sesiones.como("PARTICIPANTE", "BILLETERA_VER"),
            Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_VER"),
            Sesiones.como("SERVICIO_INVERSIONES", "ENTREGA_EJECUTAR"),
            Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")
        }) {
            mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                            .with(sesion)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(titularidad);
    }

    @Test
    @DisplayName("la credencial de SERVICIO de entregas verifica la titularidad y recibe SOLO si/no; el caso de uso la"
            + " recibe como actor del servicio")
    void servicioDeEntregasVerificaSoloSiONo() throws Exception {
        when(titularidad.coincide(any(), any(), any(), any(), any(), any())).thenReturn(true);

        String cuerpo = mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                        .with(Sesiones.como("SERVICIO_ENTREGAS"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"1234567\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coincide").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Contesta si/no: ni el nombre ni el documento guardados salen en la respuesta.
        assertThat(cuerpo).isEqualTo("{\"coincide\":true}");
        verify(titularidad).coincide(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName(
            "AMB-F15 · el Token-Del-Operador que reenvia entregas (el de la persona) llega tal cual al caso de uso;"
                    + " sin la cabecera llega null y kyc pregunta con su propia peticion")
    void elTokenDeLaPersonaLlegaReenviado() throws Exception {
        when(titularidad.coincide(any(), any(), any(), any(), any(), any())).thenReturn(true);

        mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                        .with(Sesiones.como("SERVICIO_ENTREGAS"))
                        .header("Token-Del-Operador", "token-de-la-persona-sintetico")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"1234567\"}"))
                .andExpect(status().isOk());
        verify(titularidad).coincide(eq(USUARIO), any(), any(), any(), any(), eq("token-de-la-persona-sintetico"));

        mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                        .with(Sesiones.como("SERVICIO_ENTREGAS"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"1234567\"}"))
                .andExpect(status().isOk());
        verify(titularidad).coincide(eq(USUARIO), any(), any(), any(), any(), isNull());
    }

    @Test
    @DisplayName(
            "rechaza: la puerta del servicio de entregas es SOLO suya; otros servicios y personas (con o sin permisos"
                    + " de otras areas) siguen en 403")
    void rechazaATodoLoQueNoSeaEntregas() throws Exception {
        String cuerpo = "{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"1234567\"}";
        for (RequestPostProcessor sesion : new RequestPostProcessor[] {
            Sesiones.como("SERVICIO_INVERSIONES"),
            Sesiones.como("SERVICIO_INVERSIONES", "BILLETERA_OPERAR"),
            Sesiones.como("SERVICIO_IDENTIDAD"),
            Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"),
            Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR", "BILLETERA_OPERAR"),
            Sesiones.como("TESORERIA", "ENTREGA_EJECUTAR"),
            Sesiones.como("RESPONSABLE_RIESGOS", "ENTREGA_AUTORIZAR"),
            Sesiones.sinPermisos()
        }) {
            mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                            .with(sesion)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(titularidad);
    }

    @Test
    @DisplayName("CU-01 · verificar titularidad contesta si coincide, no que hay guardado")
    void verificarTitularidad() throws Exception {
        when(titularidad.coincide(any(), any(), any(), any(), any(), any())).thenReturn(false);

        String cuerpo = mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                        .with(Sesiones.como("ANALISTA_CUMPLIMIENTO", "DATOS_SENSIBLES_LEER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"1234567\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coincide").value(false))
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Si contestara «no coincide, el guardado es X», seria un oraculo para
        // adivinar el documento de cualquiera a fuerza de intentos.
        assertThat(cuerpo).doesNotContain("Pablo").doesNotContain("1234567");
    }

    @Test
    @DisplayName("CU-01 · 400: la titularidad con un documento mas corto que el minimo del contrato")
    void documentoDemasiadoCorto() throws Exception {
        mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                        .with(Sesiones.como("ANALISTA_CUMPLIMIENTO", "DATOS_SENSIBLES_LEER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"12\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(titularidad);
    }

    @Test
    @DisplayName("H4.S3.M4 · identidad no disponible: 422 AP-CU01-13, nunca un 500, y sin datos de la consulta")
    void identidadNoDisponibleEs422() throws Exception {
        when(titularidad.coincide(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(1, 13), "No pudimos consultar los datos de identidad."));

        String cuerpo = mvc.perform(post("/usuarios/{id}/titularidad/verificacion", USUARIO)
                        .with(Sesiones.como("SERVICIO_ENTREGAS"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"1234567\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-13"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo).doesNotContain("Pablo").doesNotContain("1234567");
    }

    @Test
    @DisplayName("200: guarda borrador de onboarding exitosamente")
    void guardarBorrador() throws Exception {
        UUID verificacion = UUID.fromString("dddddddd-0000-4000-8000-000000000003");
        when(guardarBorrador.ejecutar(any(), any(), any())).thenAnswer(inv -> inv.getArgument(1));

        mvc.perform(
                        put("/usuarios/verificaciones/correo/{id}/borrador", verificacion)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                        {
                          "correo": "pablo@example.com",
                          "telefonoE164": "+59171234567",
                          "nombres": "Pablo",
                          "apellidos": "Arauz",
                          "pasoPendiente": "documento"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombres").value("Pablo"));

        verify(guardarBorrador).ejecutar(any(), any(), any());
    }

    @Test
    @DisplayName("H4.S3.M4 · borrador: correo no confirmado es 422 AP-CU01-09 e identidad caida 422 AP-CU01-13")
    void borradorRechazadoPorIdentidad() throws Exception {
        UUID verificacion = UUID.fromString("dddddddd-0000-4000-8000-000000000004");
        when(guardarBorrador.ejecutar(any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(1, 9), "La verificacion no corresponde al correo."))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(1, 13), "No pudimos consultar los datos de identidad."));
        String cuerpo = "{\"correo\":\"pablo@example.com\",\"pasoPendiente\":\"datos\"}";

        mvc.perform(put("/usuarios/verificaciones/correo/{id}/borrador", verificacion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-09"));
        mvc.perform(put("/usuarios/verificaciones/correo/{id}/borrador", verificacion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-13"));
    }
}
