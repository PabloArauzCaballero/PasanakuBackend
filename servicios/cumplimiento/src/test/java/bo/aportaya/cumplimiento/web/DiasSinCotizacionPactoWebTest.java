package bo.aportaya.cumplimiento.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.DiaSinCotizacion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * La mitad PRODUCTORA de {@code contratos/pactos/tarifas-cumplimiento-dias-sin-cotizacion.json}. La sesion se arma con los
 * permisos que la SEMILLA le da a Tesoreria, que es el token que tarifas reenvia.
 */
@PruebaWeb(UifController.class)
@Import(OperacionesUifWeb.class)
class DiasSinCotizacionPactoWebTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final JsonNode PACTO = leer("contratos/pactos/tarifas-cumplimiento-dias-sin-cotizacion.json");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarFormulariosDeOperaciones consulta;

    @MockitoBean
    private TableroDeCumplimientoWeb tablero;

    @MockitoBean
    private AccionesDeCumplimientoWeb acciones;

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

    @Test
    @DisplayName(
            "pacto · correcto y limite: con dias esperando y sin ninguno, con la cuenta de Tesoreria de la semilla")
    void responde() throws Exception {
        for (JsonNode i : PACTO.path("interacciones")) {
            JsonNode ejemplo = i.at("/respuesta/ejemplo");
            when(consulta.sinCotizacion(any()))
                    .thenReturn(deLista(ejemplo.path("dias"))
                            .map(d -> new DiaSinCotizacion(
                                    LocalDate.parse(d.path("fecha").asText()),
                                    d.path("cuantas").asInt()))
                            .toList());
            String cuerpo = mvc.perform(get(i.at("/peticion/ruta").asText()).with(cuentaDe("TESORERIA")))
                    .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertThat(JSON.readTree(cuerpo)).isEqualTo(ejemplo);
        }
    }

    @Test
    @DisplayName("invalido: sin el permiso, 403; sin token, 401")
    void otrasIdentidades() throws Exception {
        String ruta = PACTO.at("/interacciones/0/peticion/ruta").asText();
        mvc.perform(get(ruta).with(cuentaDe("PARTICIPANTE"))).andExpect(status().isForbidden());
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        verifyNoInteractions(consulta);
    }
}
