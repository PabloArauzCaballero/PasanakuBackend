package bo.aportaya.auditoria.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Sistemas se abre con su propio permiso, cargo por cargo, con los permisos que la semilla real le da a cada uno: el de
 * auditoria ya no alcanza.
 */
@PruebaWeb(IndicadoresController.class)
class RutasDeSistemasPorCargoWebTest {

    private static final String SEMILLA = "infra/seeders/minimos/10-roles-y-permisos.json";
    private static final List<String> RUTAS = List.of(
            "/indicadores/operacion/endpoints",
            "/indicadores/operacion/servicios",
            "/indicadores/operacion/servicios/aportes",
            "/indicadores/operacion/outbox",
            "/indicadores/operacion/incidentes",
            "/indicadores/catalogo-de-datos",
            "/indicadores/catalogo-de-datos/resumen",
            "/indicadores/catalogo-de-datos/tablas",
            "/indicadores/catalogo-de-datos/tablas/aportes/pago");

    @Autowired
    private MockMvc mvc;

    // Sistemas › Incidentes: comparte controlador; no se llama aca.

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarIncidentesOperativos consultarIncidentes;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.OutboxPorServicio outboxPorServicio;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarCatalogoDeDatos consultarCatalogo;

    // El resto del controlador: no se llama aca.
    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CatalogoDeDatosVigente vigente;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU98PublicarTablero cu98;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.EndpointsDelDia endpointsDelDia;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.SaludDeServicios saludDeServicios;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU130GobernarFichaDeTabla cu130;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU131RevisarColumna cu131;

    private static Map<String, Set<String>> permisosPorCargo() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(SEMILLA))) {
            p = p.getParent();
        }
        assertThat(p).as("existe %s", SEMILLA).isNotNull();
        Map<String, Set<String>> cargos = new LinkedHashMap<>();
        for (JsonNode bloque :
                new ObjectMapper().readTree(p.resolve(SEMILLA).toFile()).path("bloques")) {
            for (JsonNode fila : bloque.path("filas")) {
                String rol = fila.at("/rol_id/codigo").asText("");
                String permiso = fila.at("/permiso_id/codigo").asText("");
                if (!rol.isEmpty() && !permiso.isEmpty()) {
                    cargos.computeIfAbsent(rol, r -> new TreeSet<>()).add(permiso);
                }
            }
        }
        return cargos;
    }

    private static RequestPostProcessor cuenta(String rol, Set<String> permisos) {
        var codigos = new java.util.ArrayList<String>();
        codigos.add(rol);
        codigos.addAll(permisos);
        return Sesiones.como("OPERADOR", codigos.toArray(String[]::new));
    }

    @Test
    @DisplayName("Sistemas · cada cargo entra solo si la semilla le da TABLERO_SISTEMAS_VER")
    void porCargo() throws Exception {
        var cargos = permisosPorCargo();
        for (var cargo : cargos.entrySet()) {
            boolean entra = cargo.getValue().contains("TABLERO_SISTEMAS_VER");
            for (String ruta : RUTAS) {
                int estado = estadoDe(ruta, cargo.getKey(), cargo.getValue());
                assertThat(estado == 403)
                        .as("%s en %s respondio %s", cargo.getKey(), ruta, estado)
                        .isEqualTo(!entra);
            }
        }
    }

    @Test
    @DisplayName(
            "Sistemas · Contabilidad conserva la auditoria pero no entra; auditoria y seguridad entran con el permiso propio")
    void contabilidadNo() throws Exception {
        var cargos = permisosPorCargo();
        assertThat(cargos.get("CONTABILIDAD")).contains("AUDITORIA_LEER").doesNotContain("TABLERO_SISTEMAS_VER");
        for (String rol : List.of("AUDITOR_INTERNO", "AUDITOR_READONLY", "RESPONSABLE_SEGURIDAD")) {
            assertThat(cargos.get(rol)).contains("AUDITORIA_LEER", "TABLERO_SISTEMAS_VER");
        }
    }

    /** El guardia responde antes de llegar al caso de uso; lo demas, con dobles vacios, puede fallar despues. */
    private int estadoDe(String ruta, String rol, Set<String> permisos) {
        try {
            return mvc.perform(get(ruta).with(cuenta(rol, permisos)))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        } catch (Exception despuesDelGuardia) {
            return 500;
        }
    }
}
