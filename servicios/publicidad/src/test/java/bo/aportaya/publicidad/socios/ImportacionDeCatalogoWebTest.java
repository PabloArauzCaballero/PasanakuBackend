package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.CU144CargarCatalogo;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Cabecera;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Vista;
import bo.aportaya.publicidad.socios.dominio.ValidadorDeFila.ErrorDeCelda;
import bo.aportaya.publicidad.web.SociosController;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S2.M2–M4 · el contrato HTTP de la importacion del catalogo: 201 con la vista previa por celda (sin la clave interna
 * de la imagen), el portal (PORTAL_SOCIO) y el operador admitidos, 401/403 sin permiso, 404 BOLA, 403 AP-CU147-04 para
 * ATENCION, 422 AP-CU144-01, 409 AP-CU144-02/03. La base: CU144CargarCatalogoTest. Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class ImportacionDeCatalogoWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000f1");
    static final UUID IMP = UUID.fromString("5a000000-0000-4000-8000-0000000000f2");
    static final String RUTA = "/socios/" + SOCIO + "/importaciones";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU144CargarCatalogo cu144;

    static Vista vista(String estado) {
        var ahora = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);
        return new Vista(
                new Cabecera(IMP, SOCIO, "CSV", estado, 1, 0, 1, "k", UUID.randomUUID(), ahora, null),
                List.of(new Fila(
                        1,
                        "CON_ERROR",
                        Map.of("titulo", "Taza", "precio", "12,5"),
                        "socios/x/productos/secreta",
                        List.of(new ErrorDeCelda("precio", "FORMATO", "Con punto y dos decimales.")),
                        null)),
                Optional.of("1"));
    }

    static MockMultipartFile planilla() {
        return new MockMultipartFile(
                "planilla", "catalogo.csv", "text/csv", BaseDeSocios.csv("Taza,,12.50,,3,HOGAR,a.jpg,"));
    }

    @Test
    @DisplayName("cargar desde el portal: 201 con el error en su celda y sin la clave interna de la imagen")
    void cargar() throws Exception {
        when(cu144.cargar(eq(SOCIO), any(), isNull(), anyString(), any(), eq(false)))
                .thenReturn(vista("CON_ERRORES"));
        mvc.perform(multipart(RUTA)
                        .file(planilla())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("CON_ERRORES"))
                .andExpect(jsonPath("$.filas[0].errores[0].columna").value("precio"))
                .andExpect(jsonPath("$.filas[0].errores[0].codigo").value("FORMATO"))
                .andExpect(jsonPath("$.filas[0].datos.precio").value("12,5"))
                .andExpect(jsonPath("$.filas[0].datos._claveImagen").doesNotExist())
                .andExpect(jsonPath("$.proximoCursor").value("1"));
    }

    @Test
    @DisplayName("cargar sin sesión 401 y sin permiso 403, sin llegar al caso de uso")
    void cargarSinPermiso() throws Exception {
        mvc.perform(multipart(RUTA).file(planilla()).header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart(RUTA)
                        .file(planilla())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("PARTICIPANTE", "GRUPOS_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu144);
    }

    @Test
    @DisplayName("cargar: otro socio 404, ATENCION 403 AP-CU147-04, planilla ajena 422 AP-CU144-01; el operador entra")
    void cargarRechazos() throws Exception {
        when(cu144.cargar(eq(SOCIO), any(), isNull(), anyString(), any(), anyBoolean()))
                .thenThrow(ErrorDeSocio.noEncontrado())
                .thenThrow(ErrorDeSocio.rolInsuficiente("AP-CU147-04"))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(144, 1), "Encabezados ajenos."))
                .thenReturn(vista("LISTA"));
        mvc.perform(multipart(RUTA)
                        .file(planilla())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotFound());
        mvc.perform(multipart(RUTA)
                        .file(planilla())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU147-04"));
        mvc.perform(multipart(RUTA)
                        .file(planilla())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU144-01"));
        mvc.perform(multipart(RUTA)
                        .file(planilla())
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("ver: 200 paginado; confirmar con errores 409 AP-CU144-02; descartar cerrada 409 AP-CU144-03")
    void verConfirmarDescartar() throws Exception {
        when(cu144.ver(eq(SOCIO), eq(IMP), eq(true), eq(10), isNull(), any(), eq(false)))
                .thenReturn(vista("CON_ERRORES"));
        mvc.perform(get(RUTA + "/" + IMP + "?soloConErrores=true&limite=10")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filas[0].numeroFila").value(1));
        when(cu144.confirmar(eq(SOCIO), eq(IMP), any(), eq(false)))
                .thenThrow(ErrorDeSocio.conflicto("AP-CU144-02", "con errores"));
        mvc.perform(post(RUTA + "/" + IMP + "/confirmacion")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU144-02"));
        when(cu144.descartar(eq(SOCIO), eq(IMP), any(), eq(false)))
                .thenThrow(ErrorDeSocio.conflicto("AP-CU144-03", "cerrada"));
        mvc.perform(post(RUTA + "/" + IMP + "/descarte")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU144-03"));
        mvc.perform(post(RUTA + "/" + IMP + "/confirmacion").header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }
}
