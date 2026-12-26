package bo.aportaya.kyc.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02RevisarExpediente;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-02 · la foto del expediente es un archivo, y un rechazo se lee aunque quien la pide solo acepte bytes. */
@PruebaWeb(VerificacionesController.class)
class FotoDelExpedienteEnOtroFormatoWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU02RevisarExpediente revision;

    @Test
    @DisplayName(
            "tipo de respuesta: pedir JSON da el archivo igual, y un rechazo sale en JSON aunque solo se acepte el archivo")
    void tipoDeRespuesta() throws Exception {
        when(revision.contenido(any(), any(), any(), any(), any()))
                .thenReturn(new bo.aportaya.plataforma.archivos.ContenidoAlmacenado(
                        new java.io.ByteArrayInputStream(new byte[] {1}), 1, "image/png"))
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(1, 1), "No se puede."));

        mvc.perform(get("/identidad/verificaciones/{id}/fotos/{cara}/contenido", UUID.randomUUID(), "ANVERSO")
                        .param("motivo", "REVISION_DEL_ALTA")
                        .header("Accept", "application/json")
                        .with(Sesiones.como("BACKOFFICE", "DOCUMENTO_IDENTIDAD_VER")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("image/png"));
        mvc.perform(get("/identidad/verificaciones/{id}/fotos/{cara}/contenido", UUID.randomUUID(), "ANVERSO")
                        .param("motivo", "REVISION_DEL_ALTA")
                        .header("Accept", "application/octet-stream")
                        .with(Sesiones.como("BACKOFFICE", "DOCUMENTO_IDENTIDAD_VER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.codigo").value("AP-CU01-01"));
    }
}
