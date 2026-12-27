package bo.aportaya.kyc.web;

import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.aceptarTokensDe;
import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.tokenDeAltaDe;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02ConsultarEstadoDeVerificacion;
import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code GET /usuarios/{id}/verificacion}: casos complementarios (sin expediente, rechazo con motivo).
 *
 * <p>H4.S3.M4: se mudo de identidad con el mismo nombre de clase y las mismas aserciones; el token de alta lo valida
 * el doble de {@link ConDoblesDeUsuariosApi}.
 */
@ConDoblesDeUsuariosApi
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
@DisplayName("GET /usuarios/{id}/verificacion — casos complementarios")
class EstadoDeVerificacionWebTestComplemento {

    private static final UUID USUARIO = Sesiones.USUARIO;
    private static final String MOTIVO = "La cara no coincide con el documento.";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU02ConsultarEstadoDeVerificacion estadoDeVerificacion;

    @Autowired
    private TokenDeAltaFirmado tokenDeAlta;

    @BeforeEach
    void tokens() {
        aceptarTokensDe(tokenDeAlta, USUARIO);
    }

    private void existeElExpediente(String estado, String motivo) {
        when(estadoDeVerificacion.ejecutar(eq(USUARIO), any(), any()))
                .thenReturn(new ExpedienteDeIdentidad(
                        UUID.fromString("dddddddd-0000-4000-8000-000000000001"),
                        USUARIO,
                        "Bruno Prueba",
                        "CI SC",
                        estado,
                        OffsetDateTime.now(),
                        null,
                        motivo,
                        List.of("ANVERSO"),
                        LocalDate.of(2030, 1, 15)));
    }

    @Test
    @DisplayName("CU-02 · 422 cuando todavia no existe un expediente para su titular")
    void sinExpedienteEs422() throws Exception {
        when(estadoDeVerificacion.ejecutar(eq(USUARIO), any(), any()))
                .thenThrow(new ErrorDeDominio("Todavia no hay un expediente abierto para esa persona"));

        mvc.perform(get("/usuarios/{id}/verificacion", USUARIO).header("Token-De-Alta", tokenDeAltaDe(USUARIO)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("CU-02 · RECHAZADA con motivo llega correctamente al titular")
    void rechazadaConMotivo() throws Exception {
        existeElExpediente("RECHAZADA", MOTIVO);

        mvc.perform(get("/usuarios/{id}/verificacion", USUARIO).header("Token-De-Alta", tokenDeAltaDe(USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.motivoRechazo").value(MOTIVO));
    }
}
