package bo.aportaya.cumplimiento.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52ResponderReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarEfectoDelReclamo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * La mitad PRODUCTORA de {@code contratos/pactos/garantia-cumplimiento-reclamo-que-frena.json}. La sesion de garantia se arma
 * con los permisos que la SEMILLA le da a su rol, no con los que la prueba quiera: el permiso que faltaba estuvo escondido
 * porque las pruebas se lo ponian a mano, y garantia no podia restringir a nadie.
 */
@PruebaWeb(ReclamosController.class)
class FrenoDeReclamoPactoWebTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final JsonNode PACTO = leer("contratos/pactos/garantia-cumplimiento-reclamo-que-frena.json");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarEfectoDelReclamo efecto;

    @MockitoBean
    private ConsultarBandejaDeReclamos bandeja;

    @MockitoBean
    private CU52AtenderReclamo cu52;

    @MockitoBean
    private CU52ResponderReclamo respuestas;

    private static JsonNode leer(String archivo) {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("existe %s", archivo).isNotNull();
        try {
            return JSON.readTree(p.resolve(archivo).toFile());
        } catch (java.io.IOException ilegible) {
            throw new java.io.UncheckedIOException(ilegible);
        }
    }

    private static Stream<JsonNode> deLista(JsonNode lista) {
        return StreamSupport.stream(lista.spliterator(), false);
    }

    /** Piso BACKOFFICE, el rol de servicio y sus permisos de la semilla: el token que identidad le emite. */
    private static RequestPostProcessor cuentaDe(String rol) {
        List<String> permisos = deLista(
                        leer("infra/seeders/minimos/10-roles-y-permisos.json").path("bloques"))
                .flatMap(bloque -> deLista(bloque.path("filas")))
                .filter(fila -> rol.equals(fila.at("/rol_id/codigo").asText()))
                .map(fila -> fila.at("/permiso_id/codigo").asText())
                .toList();
        return Sesiones.de(
                Sesiones.USUARIO,
                "BACKOFFICE",
                Stream.concat(Stream.of(rol), permisos.stream()).toArray(String[]::new));
    }

    private static JsonNode interaccion(String id) {
        return deLista(PACTO.path("interacciones"))
                .filter(i -> id.equals(i.path("id").asText()))
                .findFirst()
                .orElseThrow();
    }

    private void responde(String id) throws Exception {
        JsonNode i = interaccion(id);
        JsonNode ejemplo = i.at("/respuesta/ejemplo");
        when(efecto.frenaLaDeuda(eq(UUID.fromString(ejemplo.path("usuarioId").asText())), any(), any()))
                .thenReturn(ejemplo.path("frena").asBoolean());
        String cuerpo = mvc.perform(get(i.at("/peticion/ruta").asText()).with(cuentaDe("SERVICIO_GARANTIA")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(JSON.readTree(cuerpo)).isEqualTo(ejemplo);
    }

    @Test
    @DisplayName("pacto · correcto: la cuenta de garantia, con sus permisos de la semilla, recibe solo si o no")
    void siONo() throws Exception {
        responde("sin-reclamo-que-frene");
        responde("con-reclamo-que-frena");
    }

    @Test
    @DisplayName("limite: esa misma cuenta no ve el rastro de los casos, ni la bandeja, ni la ficha")
    void nadaMasQueEso() throws Exception {
        UUID alguien = UUID.randomUUID();
        for (String ruta : List.of("/reclamos/usuarios/" + alguien + "/efecto", "/reclamos", "/reclamos/" + alguien)) {
            mvc.perform(get(ruta).with(cuentaDe("SERVICIO_GARANTIA"))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(efecto, bandeja, cu52);
    }

    @Test
    @DisplayName("invalido: otra cuenta de servicio, el personal de reclamos o una persona reciben 403; sin token, 401")
    void otrasIdentidades() throws Exception {
        String ruta = interaccion("otra-identidad").at("/peticion/ruta").asText();
        for (String rol : List.of(
                interaccion("otra-identidad").at("/peticion/identidad").asText(),
                "SERVICIO_ENTREGAS",
                "SERVICIO_GRUPOS",
                "SOPORTE",
                "OFICIAL_CUMPLIMIENTO",
                "PARTICIPANTE")) {
            mvc.perform(get(ruta).with(cuentaDe(rol))).andExpect(status().isForbidden());
        }
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        verifyNoInteractions(efecto);
    }

    @Test
    @DisplayName("invalido: una persona no puede preguntar por los reclamos de otra")
    void porOtraPersona() throws Exception {
        mvc.perform(get("/reclamos/usuarios/{id}/frena-deuda", Sesiones.OTRO_USUARIO)
                        .with(cuentaDe("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(efecto);
    }
}
