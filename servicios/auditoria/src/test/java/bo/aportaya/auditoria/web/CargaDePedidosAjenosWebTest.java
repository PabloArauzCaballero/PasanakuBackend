package bo.aportaya.auditoria.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.AtenderDerechosDeDatos;
import bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos;
import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-07 · el pedido en nombre de otra persona lo carga solo Cumplimiento. */
@PruebaWeb(AuditoriaController.class)
@Import(DerechosDeDatosWeb.class)
@MockitoBean(types = {GestionarCatalogosOperativos.class, ConsultarBitacora.class})
class CargaDePedidosAjenosWebTest {

    private static final String PEDIDO = "{\"usuarioId\":\"a0000000-0000-4000-8000-00000000beef\","
            + "\"tipo\":\"CANCELACION\",\"descripcion\":\"Quiero que borren mis datos\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU07EjercerDerechos pedir;

    @MockitoBean
    private AtenderDerechosDeDatos atender;

    @ParameterizedTest
    @DisplayName("403: ningun otro cargo abre el pedido de otra persona, y nadie llega al caso de uso")
    @ValueSource(
            strings = {
                "SOPORTE",
                "SUPPORT_AGENT",
                "SUPPORT_MANAGER",
                "SUPERVISOR_CUMPLIMIENTO",
                "PUNTO_RECLAMO",
                "OPERATIONS_MANAGER",
                "ADMIN_PLATAFORMA",
                "SUPER_ADMIN",
                "SYSTEMS_ADMIN",
                "RESPONSABLE_SEGURIDAD",
                "AUDITOR_INTERNO",
                "DIRECCION",
                "DATA_GOVERNANCE_MANAGER"
            })
    void otrosCargos(String cargo) throws Exception {
        mvc.perform(post("/auditoria/derechos")
                        .with(Sesiones.como(cargo, cargo))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO))
                .andExpect(status().isForbidden());

        verifyNoInteractions(pedir, atender);
    }

    @Test
    @DisplayName("la siembra da el permiso de atender datos personales solo a cargos de Cumplimiento")
    void soloCumplimientoTieneElPermiso() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.exists(raiz.resolve("settings.gradle.kts"))) {
            raiz = raiz.getParent();
        }
        String siembra = Files.readString(raiz.resolve("infra/seeders/minimos/10-roles-y-permisos.json"));
        var asignacion = Pattern.compile("\"rol_id\"\\s*:\\s*\\{[^}]*\"codigo\"\\s*:\\s*\"([A-Z_]+)\"[^}]*\\}\\s*,"
                + "\\s*\"permiso_id\"\\s*:\\s*\\{[^}]*\"codigo\"\\s*:\\s*\"DERECHOS_DATOS_ATENDER\"");

        List<String> cargos =
                asignacion.matcher(siembra).results().map(r -> r.group(1)).toList();

        assertThat(cargos)
                .containsExactlyInAnyOrder(
                        "OFICIAL_CUMPLIMIENTO", "COMPLIANCE_MANAGER", "ANALISTA_CUMPLIMIENTO", "COMPLIANCE_ANALYST");
    }
}
