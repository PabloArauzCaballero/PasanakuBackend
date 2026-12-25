package bo.aportaya.kyc.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02RevisarExpediente;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H4.S3.M4 (AMB-F10) · el portal de riesgo cuando identidad no responde: los datos del titular salen de su API, y si
 * no estan la respuesta es 422 {@code AP-CU01-13} —un error del contrato que el backoffice muestra y permite
 * reintentar—, nunca un 500 ni una cola con nombres vacios. El cuerpo no lleva ningun dato del expediente.
 */
@PruebaWeb(VerificacionesController.class)
class VerificacionesSinIdentidadWebTest {

    private static final UUID VERIFICACION = UUID.fromString("dddddddd-0000-4000-8000-000000000011");
    private static final ErrorDeNegocio SIN_IDENTIDAD =
            new ErrorDeNegocio(CodigoError.de(1, 13), "No pudimos consultar los datos de identidad.");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU02RevisarExpediente revision;

    @Test
    @DisplayName("la cola sin identidad es 422 AP-CU01-13, nunca un 500")
    void colaSinIdentidad() throws Exception {
        when(revision.cola(any(), any(), any())).thenThrow(SIN_IDENTIDAD);

        String cuerpo = mvc.perform(
                        get("/identidad/verificaciones").with(Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-13"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo).doesNotContain("verificacionId");
    }

    @Test
    @DisplayName("la decision queda escrita; si despues no se puede leer al titular, 422 AP-CU01-13 y no un 500")
    void decisionSinIdentidadParaLaRespuesta() throws Exception {
        when(revision.expediente(eq(VERIFICACION), any(), any())).thenThrow(SIN_IDENTIDAD);

        mvc.perform(post("/identidad/verificaciones/{id}/decision", VERIFICACION)
                        .with(Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER", "DOCUMENTO_IDENTIDAD_VER"))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"APROBAR\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-13"));
        verify(revision).resolver(eq(VERIFICACION), eq("APROBAR"), eq(null), any());
    }
}
