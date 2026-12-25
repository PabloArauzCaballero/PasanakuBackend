package bo.aportaya.publicidad.socios;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb;
import bo.aportaya.publicidad.socios.aplicacion.CU145UsuariosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU147ProductosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.DocumentosDelExpediente;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * D-2: ver y administrar publicidad ({@code PUBLICIDAD_ADMINISTRAR}, el permiso del administrador) no abre nada de los
 * socios: ni el alta, ni el expediente y sus documentos, ni sus usuarios, ni sus productos. La cuenta bancaria del socio
 * vive en nucleo-financiero ({@code AdministrarPublicidadNoTocaCuentasWebTest}).
 */
@PruebaWeb(SociosController.class)
class AdministrarPublicidadNoAbreSociosWebTest {

    private static final String ID = "5a000000-0000-4000-8000-0000000000c1";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU143AltaDeSocioConKyb cu143;

    @MockitoBean
    private ExpedientesDeSocio expedientes;

    @MockitoBean
    private DocumentosDelExpediente documentos;

    @MockitoBean
    private CU145UsuariosDelSocio usuarios;

    @MockitoBean
    private CU147ProductosDelSocio productos;

    @ParameterizedTest(name = "{0} {1}: 403")
    @CsvSource({
        "POST, /socios/expedientes",
        "GET, /socios/expedientes",
        "GET, /socios/expedientes/{id}",
        "MULTIPARTE, /socios/expedientes/{id}/documentos",
        "GET, /socios/expedientes/{id}/documentos/{id}/contenido",
        "POST, /socios/expedientes/{id}/documentos/{id}/apertura",
        "PUT, /socios/expedientes/{id}/representante-legal",
        "POST, /socios/expedientes/{id}/cribado",
        "POST, /socios/expedientes/{id}/decision",
        "MULTIPARTE, /socios/{id}/importaciones",
        "GET, /socios/{id}/usuarios",
        "POST, /socios/{id}/usuarios",
        "PATCH, /socios/{id}/usuarios/{id}",
        "POST, /socios/{id}/usuarios/{id}/revocacion",
        "GET, /socios/{id}/productos",
        "POST, /socios/{id}/productos",
        "PATCH, /socios/{id}/productos/{id}",
        "GET, /socios/{id}/ventas",
        "PATCH, /socios/{id}/perfil"
    })
    void responde403(String metodo, String ruta) throws Exception {
        String destino = ruta.replace("{id}", ID);
        var pedido = "MULTIPARTE".equals(metodo)
                ? multipart(destino).file("archivo", new byte[] {1}).param("tipo", "NIT")
                : request(HttpMethod.valueOf(metodo), destino)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}");
        mvc.perform(pedido.with(Sesiones.como("ADMIN_PLATAFORMA", "PUBLICIDAD_ADMINISTRAR"))
                        .header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu143, expedientes, documentos, usuarios, productos);
    }
}
