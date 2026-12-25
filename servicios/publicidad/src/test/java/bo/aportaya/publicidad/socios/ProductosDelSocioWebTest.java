package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.CU147ProductosDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S4.M2–M3 · el contrato HTTP de los productos del socio: precio como CADENA con dos decimales y BOB, moderacion
 * PENDIENTE expuesta como EN_REVISION, sin la clave del objeto; la matriz negativa (401, 403 sin permiso, 404 BOLA,
 * 403 AP-CU147-04, 409 AP-CU147-01/02, 422 AP-CU147-03/05, 400 por precio con coma). Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class ProductosDelSocioWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000d7");
    static final UUID PROD = UUID.fromString("5a000000-0000-4000-8000-0000000000d8");
    static final String RUTA = "/socios/" + SOCIO + "/productos";
    static final String ALTA =
            "{\"titulo\":\"Taza\",\"precio\":\"45.50\",\"entregaEstimadaDias\":3,\"categoria\":\"HOGAR\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU147ProductosDelSocio cu147;

    static ProductoDelSocio producto(String estado) {
        return new ProductoDelSocio(
                PROD,
                "Taza",
                null,
                PROD,
                "socios/x/productos/y",
                new BigDecimal("45.50"),
                "BOB",
                5,
                0,
                3,
                "HOGAR",
                estado,
                "PENDIENTE",
                null,
                null,
                OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("crear: 201 con el precio en cadena y BOB, EN_REVISION y sin la clave del objeto")
    void crear() throws Exception {
        when(cu147.crear(eq(SOCIO), any(), anyString(), any(), eq(false))).thenReturn(producto("BORRADOR"));
        mvc.perform(post(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALTA)
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.precio.monto").value("45.50"))
                .andExpect(jsonPath("$.precio.moneda").value("BOB"))
                .andExpect(jsonPath("$.estadoModeracion").value("EN_REVISION"))
                .andExpect(jsonPath("$.imagenUrl").doesNotExist())
                .andExpect(jsonPath("$.claveImagen").doesNotExist());
    }

    @Test
    @DisplayName("crear con precio 12,5 o un campo desconocido: 400; sin sesión 401; sin permiso 403")
    void crearNegativos() throws Exception {
        for (String cuerpo : List.of(ALTA.replace("45.50", "12,5"), ALTA.replace("}", ",\"estado\":\"PUBLICADA\"}"))) {
            mvc.perform(post(RUTA)
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo)
                            .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALTA))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ALTA)
                        .with(Sesiones.como("PARTICIPANTE", "GRUPOS_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu147);
    }

    @Test
    @DisplayName("crear: ATENCION 403 AP-CU147-04, otro socio 404, categoría 422 AP-CU147-03")
    void crearRechazos() throws Exception {
        when(cu147.crear(eq(SOCIO), any(), anyString(), any(), eq(false)))
                .thenThrow(ErrorDeSocio.rolInsuficiente("AP-CU147-04"))
                .thenThrow(ErrorDeSocio.noEncontrado())
                .thenThrow(new ErrorDeNegocio(CodigoError.de(147, 3), "categoria"));
        int[] estados = {403, 404, 422};
        for (int e : estados) {
            mvc.perform(post(RUTA)
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(ALTA)
                            .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                    .andExpect(status().is(e));
        }
    }

    @Test
    @DisplayName("listar 200 con cursor; editar retirado 409 AP-CU147-01; estado sin aprobar 409 AP-CU147-02")
    void listarEditarEstado() throws Exception {
        when(cu147.listar(eq(SOCIO), eq("BORRADOR"), eq(10), isNull(), any(), eq(true)))
                .thenReturn(new CU147ProductosDelSocio.Pagina(List.of(producto("BORRADOR")), Optional.of("c")));
        mvc.perform(get(RUTA + "?estado=BORRADOR&limite=10")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].publicacionId").value(PROD.toString()))
                .andExpect(jsonPath("$.proximoCursor").value("c"));
        when(cu147.editar(eq(SOCIO), eq(PROD), any(), any(), eq(false)))
                .thenThrow(ErrorDeSocio.conflicto("AP-CU147-01", "retirado"));
        mvc.perform(patch(RUTA + "/" + PROD)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"precio\":\"50.00\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU147-01"));
        when(cu147.cambiarEstado(eq(SOCIO), eq(PROD), eq("PUBLICAR"), any(), eq(false)))
                .thenThrow(ErrorDeSocio.conflicto("AP-CU147-02", "sin aprobar"));
        mvc.perform(post(RUTA + "/" + PROD + "/estado")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accion\":\"PUBLICAR\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU147-02"));
    }

    @Test
    @DisplayName("imagen: 200 con la de tipo real; un PDF 422 AP-CU147-05; más de 5 MB 413")
    void imagen() throws Exception {
        when(cu147.imagen(eq(SOCIO), eq(PROD), any(), any(), eq(false)))
                .thenReturn(producto("BORRADOR"))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(147, 5), "tipo"))
                .thenThrow(new ErrorDeSocio(413, "AP-VAL-02", "grande"));
        int[] estados = {200, 422, 413};
        for (int e : estados) {
            mvc.perform(multipart(RUTA + "/" + PROD + "/imagen")
                            .file(new MockMultipartFile("archivo", "a.png", "image/png", BaseDeSocios.png()))
                            .header("Idempotency-Key", UUID.randomUUID())
                            .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                    .andExpect(status().is(e));
        }
    }
}
