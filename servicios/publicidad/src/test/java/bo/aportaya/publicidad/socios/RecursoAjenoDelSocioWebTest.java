package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.CU150AnaliticaDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.DocumentosDelExpediente;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Recurso AJENO (BOLA) del portal y del expediente del socio: el caso de uso responde "no encontrado" (sin contar si
 * existe) y el borde devuelve 404. El caso de uso esta sustituido (Mockito): prueba el mapeo HTTP; la decision de
 * fondo vive en CU143* y CU150* contra la base. Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class RecursoAjenoDelSocioWebTest {

    private static final UUID AJENO = UUID.fromString("5a000000-0000-4000-8000-0000000000b9");
    private static final String CLAVE = "5a000000-0000-4000-8000-0000000000f9";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU150AnaliticaDelSocio cu150;

    @MockitoBean
    private DocumentosDelExpediente documentos;

    @Test
    @DisplayName("404 del socio ajeno en el portal: las reseñas de otro socio no se leen")
    void resenasDelPortalAjeno() throws Exception {
        when(cu150.resenas(any(), anyBoolean(), any(), any(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/" + AJENO + "/resenas").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("404 del expediente ajeno al subir un documento")
    void subirDocumentoDeSocioAjeno() throws Exception {
        when(documentos.subir(any(), anyString(), any(), anyString(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(multipart("/socios/expedientes/" + AJENO + "/documentos")
                        .file(new MockMultipartFile("archivo", "nit.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                        .param("tipo", "NIT")
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isNotFound());
    }
}
