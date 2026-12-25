package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.DocumentosDelExpediente;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Documento;
import bo.aportaya.publicidad.web.SociosController;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S1.M2 · el contrato HTTP de los documentos del expediente: multipart, 201 con la huella, 401 sin sesion, 403 desde
 * el portal (BFLA), 422 AP-CU143-03 por tipo real, 413 por tamano, 503 con el almacen caido, 404 de otro socio y la
 * descarga con su tipo real y sin cache. Lo que pasa en la base: CU143DocumentosDelExpedienteTest. Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class DocumentoDeSocioWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000c2");
    static final UUID DOC = UUID.fromString("5a000000-0000-4000-8000-0000000000d1");
    static final String RUTA = "/socios/expedientes/" + SOCIO + "/documentos";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DocumentosDelExpediente documentos;

    static MockMultipartFile archivo() {
        return new MockMultipartFile("archivo", "nit.pdf", "application/pdf", BaseDeSocios.pdf());
    }

    static Documento documento() {
        return new Documento(
                DOC,
                "NIT",
                "socios/x/documentos/y",
                "application/pdf",
                40,
                "a".repeat(64),
                "VIGENTE",
                OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("subir: 201 con tipo real, tamaño y huella; sin la clave del objeto")
    void subir() throws Exception {
        when(documentos.subir(eq(SOCIO), eq("NIT"), any(), anyString(), any())).thenReturn(documento());
        mvc.perform(multipart(RUTA)
                        .file(archivo())
                        .param("tipo", "NIT")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoContenido").value("application/pdf"))
                .andExpect(jsonPath("$.huellaSha256").value("a".repeat(64)))
                .andExpect(jsonPath("$.claveObjeto").doesNotExist());
    }

    @Test
    @DisplayName("subir: un socio ajeno del portal (otro socio) recibe 403 y no se toca el expediente ni el almacén")
    void socioAjenoDelPortalNoSubeDocumentos() throws Exception {
        mvc.perform(multipart("/socios/expedientes/" + SOCIO + "/documentos")
                        .file(archivo())
                        .param("tipo", "NIT")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(documentos);
    }

    @Test
    @DisplayName("subir sin sesión 401 y desde el portal 403, sin llegar al caso de uso")
    void subirSinPermiso() throws Exception {
        mvc.perform(multipart(RUTA).file(archivo()).param("tipo", "NIT").header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart(RUTA)
                        .file(archivo())
                        .param("tipo", "NIT")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(documentos);
    }

    @Test
    @DisplayName("subir el documento de un socio ajeno desde el portal de otro socio: 403 y no llega al caso de uso")
    void subirDocumentoDeSocioAjenoDesdeElPortal() throws Exception {
        mvc.perform(multipart("/socios/expedientes/" + SOCIO + "/documentos")
                        .file(archivo())
                        .param("tipo", "NIT")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(documentos);
    }

    @Test
    @DisplayName("subir un ejecutable renombrado: 422 AP-CU143-03; más de 10 MB: 413; almacén caído: 503 AP-CU143-08")
    void subirRechazos() throws Exception {
        when(documentos.subir(eq(SOCIO), eq("NIT"), any(), anyString(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(143, 3), "Solo PDF, JPEG o PNG."))
                .thenThrow(new ErrorDeSocio(413, "AP-VAL-02", "Supera 10 MB."))
                .thenThrow(ErrorDeSocio.noDisponible("AP-CU143-08", "caido"));
        mvc.perform(multipart(RUTA)
                        .file(archivo())
                        .param("tipo", "NIT")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-03"));
        mvc.perform(multipart(RUTA)
                        .file(archivo())
                        .param("tipo", "NIT")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isPayloadTooLarge());
        mvc.perform(multipart(RUTA)
                        .file(archivo())
                        .param("tipo", "NIT")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-08"));
    }

    @Test
    @DisplayName("descargar: 200 con el tipo real y no-store; de otro socio 404; desde el portal 403")
    void descargar() throws Exception {
        when(documentos.descargar(eq(SOCIO), eq(DOC), anyString(), any()))
                .thenReturn(new DocumentosDelExpediente.Contenido(BaseDeSocios.pdf(), "application/pdf"));
        mvc.perform(get(RUTA + "/" + DOC + "/contenido")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(BaseDeSocios.pdf()));
        UUID ajeno = UUID.randomUUID();
        when(documentos.descargar(eq(SOCIO), eq(ajeno), anyString(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get(RUTA + "/" + ajeno + "/contenido")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isNotFound());
        mvc.perform(get(RUTA + "/" + DOC + "/contenido").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("descargar: el documento sale como adjunto (Content-Disposition: attachment, nombre armado por el "
            + "servidor) y con X-Content-Type-Options: nosniff, para que el navegador no lo interprete (R0-641 BAJA-2)")
    void descargarComoAdjunto() throws Exception {
        when(documentos.descargar(eq(SOCIO), eq(DOC), anyString(), any()))
                .thenReturn(new DocumentosDelExpediente.Contenido(BaseDeSocios.pdf(), "application/pdf"));
        mvc.perform(get(RUTA + "/" + DOC + "/contenido")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"documento-" + DOC + ".pdf\""))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    @DisplayName(
            "abrir un reservado: solo el oficial, con motivo; el operador 403, el portal 403, sin sesión 401, sin motivo 400")
    void abrirReservado() throws Exception {
        when(documentos.abrirReservado(eq(SOCIO), eq(DOC), eq("Comparar la cedula"), anyString(), any()))
                .thenReturn(new DocumentosDelExpediente.Contenido(BaseDeSocios.pdf(), "application/pdf"));
        String con = "{\"motivo\":\"Comparar la cedula\"}";
        var oficial = Sesiones.como("OFICIAL_CUMPLIMIENTO");
        mvc.perform(apertura(con).with(oficial))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(BaseDeSocios.pdf()));
        mvc.perform(apertura("{}").with(oficial)).andExpect(status().isBadRequest());
        mvc.perform(apertura(con).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(apertura(con).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        mvc.perform(apertura(con)).andExpect(status().isUnauthorized());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder apertura(String cuerpo) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/socios/expedientes/{socioId}/documentos/{documentoId}/apertura", SOCIO, DOC)
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }
}
