package bo.aportaya.kyc.web;

import static bo.aportaya.kyc.web.VerificacionesControllerWebTest.EN_REVISION;
import static bo.aportaya.kyc.web.VerificacionesControllerWebTest.VERIFICACION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02RevisarExpediente;
import bo.aportaya.kyc.dominio.MotivoDeLectura;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SesionDeCargo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Condicion 116 · con los permisos que la siembra le da a cada cargo: quien ve la cedula y la cara de otra persona. */
@PruebaWeb(VerificacionesController.class)
class QuienVeElDocumentoWebTest {

    private static final String FOTO = "/identidad/verificaciones/{id}/fotos/{cara}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU02RevisarExpediente revision;

    @Test
    @DisplayName("la siembra le da el documento solo a los cuatro cargos de Cumplimiento")
    void soloCumplimiento() {
        assertThat(SesionDeCargo.cargosCon("DOCUMENTO_IDENTIDAD_VER"))
                .isEqualTo(Set.of(
                        "OFICIAL_CUMPLIMIENTO", "ANALISTA_CUMPLIMIENTO", "COMPLIANCE_MANAGER", "COMPLIANCE_ANALYST"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN_PLATAFORMA", "SUPER_ADMIN"})
    @DisplayName("rechaza: la administracion trabaja la cola con el titular ofuscado y no abre ninguna foto")
    void laAdministracionNoVeElDocumento(String cargo) throws Exception {
        when(revision.cola(eq("EN_REVISION"), any(), any())).thenReturn(List.of(EN_REVISION));

        mvc.perform(get("/identidad/verificaciones")
                        .param("estado", "EN_REVISION")
                        .with(SesionDeCargo.de(cargo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombreCompleto").value("Marisol Q."))
                .andExpect(jsonPath("$[0].correo").value("m•••@e•••.test"))
                .andExpect(jsonPath("$[0].fechaNacimiento").doesNotExist())
                .andExpect(jsonPath("$[0].edad").doesNotExist())
                .andExpect(content().string(Matchers.not(Matchers.containsString("Quispe"))));
        for (String ruta : List.of(FOTO, FOTO + "/contenido")) {
            mvc.perform(get(ruta, VERIFICACION, "SELFIE")
                            .param("motivo", "REVISION_DEL_ALTA")
                            .with(SesionDeCargo.de(cargo)))
                    .andExpect(status().isForbidden());
        }
        verify(revision, never()).foto(any(), any(), any(), any(), any());
        verify(revision, never()).contenido(any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN_PLATAFORMA", "SUPER_ADMIN"})
    @DisplayName("rechaza: quien no puede ver el documento no aprueba ni rechaza, aunque trabaje la cola (403)")
    void sinVerElDocumentoNoDecide(String cargo) throws Exception {
        mvc.perform(post("/identidad/verificaciones/{id}/decision", VERIFICACION)
                        .with(SesionDeCargo.de(cargo))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\": \"APROBAR\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        verify(revision, never()).resolver(any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"OFICIAL_CUMPLIMIENTO", "ANALISTA_CUMPLIMIENTO", "COMPLIANCE_MANAGER", "COMPLIANCE_ANALYST"})
    @DisplayName("Cumplimiento ve al titular entero y abre la foto diciendo para que")
    void cumplimientoSi(String cargo) throws Exception {
        when(revision.cola(eq("EN_REVISION"), any(), any())).thenReturn(List.of(EN_REVISION));
        when(revision.foto(
                        eq(VERIFICACION), eq("PERFIL_IZQUIERDO"), eq(MotivoDeLectura.REVISION_DEL_ALTA), any(), any()))
                .thenReturn(new CU02RevisarExpediente.Enlace(
                        "https://almacen/interno/perfil?firma=xyz", OffsetDateTime.parse("2026-03-15T14:00:00Z")));

        mvc.perform(get("/identidad/verificaciones")
                        .param("estado", "EN_REVISION")
                        .with(SesionDeCargo.de(cargo)))
                .andExpect(jsonPath("$[0].nombreCompleto").value("Marisol Quispe"))
                .andExpect(jsonPath("$[0].correo").value("marisol@example.test"))
                .andExpect(jsonPath("$[0].fechaNacimiento").isNotEmpty())
                .andExpect(jsonPath("$[0].edad").isNumber());
        mvc.perform(get(FOTO, VERIFICACION, "PERFIL_IZQUIERDO")
                        .param("motivo", "REVISION_DEL_ALTA")
                        .with(SesionDeCargo.de(cargo)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("rechaza: sin motivo, o con uno que no esta en la lista, la foto no se abre")
    void sinMotivoNo() throws Exception {
        mvc.perform(get(FOTO, VERIFICACION, "SELFIE").with(SesionDeCargo.de("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().is4xxClientError());
        mvc.perform(get(FOTO, VERIFICACION, "SELFIE")
                        .param("motivo", "CURIOSIDAD")
                        .with(SesionDeCargo.de("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().is4xxClientError());
        verify(revision, never()).foto(any(), any(), any(), any(), any());
    }
}
