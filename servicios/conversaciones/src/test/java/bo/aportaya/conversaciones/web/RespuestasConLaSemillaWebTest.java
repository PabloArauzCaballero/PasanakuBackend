package bo.aportaya.conversaciones.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.soporte.CU161RespuestasGuardadas;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaOperador;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaRespuesta;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * H8.S1.M6 · quien cambia las respuestas guardadas, con los permisos que la semilla real le da a cada cargo: la jefatura
 * de soporte entra, quien solo atiende no.
 */
@PruebaWeb(ConversacionesController.class)
class RespuestasConLaSemillaWebTest {

    private static final String SEMILLA = "infra/seeders/minimos/10-roles-y-permisos.json";
    private static final String RESPUESTAS = "/conversaciones/soporte/atencion/respuestas";
    private static final UUID ID = AtencionWebTest.T;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU161RespuestasGuardadas guardadas;

    private static List<String> permisosDe(String rol) {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(SEMILLA))) {
            p = p.getParent();
        }
        assertThat(p).as("existe %s", SEMILLA).isNotNull();
        try {
            JsonNode semilla = new ObjectMapper().readTree(p.resolve(SEMILLA).toFile());
            return deLista(semilla.path("bloques"))
                    .flatMap(bloque -> deLista(bloque.path("filas")))
                    .filter(fila -> rol.equals(fila.at("/rol_id/codigo").asText()))
                    .map(fila -> fila.at("/permiso_id/codigo").asText())
                    .toList();
        } catch (IOException ilegible) {
            throw new UncheckedIOException(ilegible);
        }
    }

    private static Stream<JsonNode> deLista(JsonNode lista) {
        return StreamSupport.stream(lista.spliterator(), false);
    }

    /** El cargo y los permisos que la semilla le da: el token que identidad le emite. */
    private static RequestPostProcessor cuentaDe(String rol) {
        return Sesiones.como(
                "OPERADOR",
                Stream.concat(Stream.of(rol), permisosDe(rol).stream()).toArray(String[]::new));
    }

    private static List<MockHttpServletRequestBuilder> cambios() {
        return List.of(
                put(RESPUESTAS + "/" + ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Pago demorado\",\"texto\":\"Tarda un dia\",\"version\":0}"),
                delete(RESPUESTAS + "/" + ID),
                get(RESPUESTAS + "/" + ID + "/versiones"));
    }

    @Test
    @DisplayName(
            "la jefatura de soporte atiende y cambia las respuestas; los reclamos de entrega los confirma Tesoreria")
    void laJefaturaEntra() throws Exception {
        assertThat(permisosDe("SUPPORT_MANAGER"))
                .containsExactlyInAnyOrder("TICKET_ATENDER", "RESPUESTA_SOPORTE_EDITAR")
                .doesNotContain("REVERSO_AUTORIZAR");
        // Decision del dueno (2026-12-30): la segunda persona de un reclamo por una compra es de Tesoreria, que
        // no investiga ni propone.
        assertThat(permisosDe("TESORERIA"))
                .contains("RECLAMO_DE_ENTREGA_CONFIRMAR")
                .doesNotContain("TICKET_ATENDER");
        for (String cargo : new String[] {"SOPORTE", "PUNTO_RECLAMO", "RESPONSABLE_RIESGOS", "RISK_MANAGER"}) {
            assertThat(permisosDe(cargo)).as(cargo).doesNotContain("RECLAMO_DE_ENTREGA_CONFIRMAR");
        }
        when(guardadas.guardar(any(), any(), any()))
                .thenReturn(new VistaRespuesta(
                        ID,
                        "Pago demorado",
                        "Tarda un dia",
                        null,
                        1,
                        new VistaOperador(AtencionWebTest.OP, "Ana", true),
                        AtencionWebTest.EN));
        when(guardadas.versiones(any(), any(), anyInt(), any()))
                .thenReturn(new CU161RespuestasGuardadas.PaginaDeVersiones(List.of(), false));
        mvc.perform(get(RESPUESTAS).with(cuentaDe("SUPPORT_MANAGER"))).andExpect(status().isOk());
        for (var pedido : cambios()) {
            mvc.perform(pedido.with(cuentaDe("SUPPORT_MANAGER"))).andExpect(status().is2xxSuccessful());
        }
    }

    @Test
    @DisplayName("quien solo atiende, con sus permisos de la semilla, las usa pero recibe 403 al cambiarlas")
    void elAgenteNo() throws Exception {
        for (String rol : List.of("SOPORTE", "SUPPORT_AGENT")) {
            assertThat(permisosDe(rol)).contains("TICKET_ATENDER").doesNotContain("RESPUESTA_SOPORTE_EDITAR");
            for (var pedido : cambios()) {
                mvc.perform(pedido.with(cuentaDe(rol))).andExpect(status().isForbidden());
            }
        }
        verifyNoInteractions(guardadas);
    }
}
