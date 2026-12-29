package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas;
import bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas;
import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** R-UIF-28 · como esta el control de personas y las dos decisiones que lo aplican: solo el oficial, y solo cantidades. */
@PruebaWeb(CribadosController.class)
class ControlDePersonasWebTest {

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia decidir;

    private static final String RUTA = "/cribados/personas/control";
    private static final String CUERPO = "{\"fundamento\":\"revisado con la direccion\"}";
    private static final OffsetDateTime CUANDO = OffsetDateTime.of(2026, 12, 25, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CribadosDePersonasWeb cribadosDePersonas;

    @MockitoBean
    private CU143CribarContraparte cribar;

    @MockitoBean
    private CU143ConsultarCribado consultar;

    @MockitoBean
    private CU143ResolverCribado resolver;

    @MockitoBean
    private LiberarSalidas liberar;

    @MockitoBean
    private ControlDePersonas control;

    private static MockHttpServletRequestBuilder decidir(String paso, String cuerpo) {
        return post(RUTA + paso)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("el oficial ve el estado y las cantidades; quien lo propuso no se dice")
    void ve() throws Exception {
        UUID proponente = UUID.randomUUID();
        when(control.ver(any()))
                .thenReturn(new SituacionDelControl(
                        Optional.of(new SituacionDelControl.Estado(
                                true, false, Optional.of(CUANDO), Optional.of(proponente), Optional.of(CUANDO))),
                        new SituacionDelControl.Conteo(40, 2, 3, 5, 1, Optional.of(CUANDO), true)));
        String cuerpo = mvc.perform(get(RUTA).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("SOLO_CUENTA"))
                .andExpect(jsonPath("$.propuesto").value(true))
                .andExpect(jsonPath("$.fuertes").value(2))
                .andExpect(jsonPath("$.sinDocumento").value(5))
                .andExpect(jsonPath("$.esperando").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(cuerpo).doesNotContain(proponente.toString());
    }

    @Test
    @DisplayName("sin haber arrancado nunca encendido se ve APAGADO")
    void apagado() throws Exception {
        when(control.ver(any()))
                .thenReturn(new SituacionDelControl(
                        Optional.empty(), new SituacionDelControl.Conteo(0, 0, 0, 0, 0, Optional.empty(), false)));
        mvc.perform(get(RUTA).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APAGADO"));
    }

    @Test
    @DisplayName("proponer y aprobar: 204; la misma persona en las dos: 409 AP-CU143-20")
    void decide() throws Exception {
        var oficial = Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER");
        mvc.perform(decidir("/propuesta", CUERPO).with(oficial)).andExpect(status().isNoContent());
        verify(control).proponer(eq("revisado con la direccion"), any());
        CU143ResolverCribado.Conflicto misma = mock(CU143ResolverCribado.Conflicto.class);
        when(misma.codigo()).thenReturn(CodigoError.de(143, 20));
        when(misma.getMessage()).thenReturn("Tiene que aprobarlo otra persona.");
        doThrow(misma).when(control).aprobar(any(), any());
        mvc.perform(decidir("/aprobacion", CUERPO).with(oficial))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-20"));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "PARTICIPANTE",
                "SERVICIO_PUBLICIDAD",
                "SOPORTE",
                "TESORERIA",
                "ADMIN_PLATAFORMA",
                "OFICIAL_CUMPLIMIENTO"
            })
    @DisplayName("otro rol no lo ve ni lo decide: 403")
    void otrosNo(String rol) throws Exception {
        var sesion = Sesiones.como(rol);
        mvc.perform(get(RUTA).with(sesion)).andExpect(status().isForbidden());
        mvc.perform(decidir("/propuesta", CUERPO).with(sesion)).andExpect(status().isForbidden());
        mvc.perform(decidir("/aprobacion", CUERPO).with(sesion)).andExpect(status().isForbidden());
        verifyNoInteractions(control);
    }

    @Test
    @DisplayName("el permiso de ver no decide: 403")
    void verNoDecide() throws Exception {
        mvc.perform(decidir("/propuesta", CUERPO).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(decidir("/aprobacion", CUERPO).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(control);
    }

    @Test
    @DisplayName("sin token 401; fundamento corto 400")
    void sinTokenNiMotivo() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        mvc.perform(decidir("/propuesta", CUERPO)).andExpect(status().isUnauthorized());
        mvc.perform(decidir("/aprobacion", CUERPO)).andExpect(status().isUnauthorized());
        mvc.perform(decidir("/propuesta", "{\"fundamento\":\"ok\"}")
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(control);
    }

    @Test
    @DisplayName("BFLA: SERVICIO_PUBLICIDAD no resuelve (no puede declararse limpio): 403")
    void publicidadNoResuelve() throws Exception {
        mvc.perform(post("/cribados/" + UUID.randomUUID() + "/resolucion")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"decision\":\"DESCARTADA\",\"fundamento\":\"homonimo sin relacion\",\"evidencia\":\"Cedula revisada\"}")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(decidir);
    }
}
