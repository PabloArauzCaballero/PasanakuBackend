package bo.aportaya.cumplimiento.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.ConsultarCribadosDePersonas;
import bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas;
import bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas;
import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.ConLaLista;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.Detalle;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.Situacion;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-06 · la bandeja y el detalle donde Cumplimiento resuelve: quien los ve y que llevan. Datos sinteticos. */
@PruebaWeb(CribadosController.class)
@Import(CribadosDePersonasWeb.class)
class CribadosDePersonasWebTest {

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia decidir;

    private static final UUID CRIBADO = UUID.fromString("00000000-0000-4000-8000-0000000000d1");
    private static final UUID PERSONA = UUID.fromString("00000000-0000-4000-8000-00000000abcd");
    private static final OffsetDateTime CUANDO = OffsetDateTime.of(2026, 12, 25, 12, 0, 0, 0, ZoneOffset.UTC);
    private static final String BANDEJA = "/cribados/personas?situacion=POR_RESOLVER&limite=1";

    @Autowired
    private MockMvc mvc;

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

    @MockitoBean
    private ConsultarCribadosDePersonas consultas;

    private static CribadoDePersona cribado(Situacion situacion) {
        return new CribadoDePersona(
                CRIBADO,
                "PERSONA_NATURAL",
                PERSONA,
                situacion,
                situacion == Situacion.POR_RESOLVER ? "COINCIDENCIA_POTENCIAL" : "DESCARTADA",
                Optional.of("FUERTE"),
                false,
                1,
                "V-1",
                true,
                CUANDO,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    @Test
    @DisplayName("la bandeja lleva a la persona enmascarada y el cursor solo si la pagina se lleno")
    void bandeja() throws Exception {
        when(consultas.bandeja(any(), any(), any(), anyInt(), any()))
                .thenReturn(List.of(cribado(Situacion.POR_RESOLVER)));
        String cuerpo = mvc.perform(get(BANDEJA).with(Sesiones.como("COMPLIANCE_MANAGER", "CRIBADO_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].persona").value("****abcd"))
                .andExpect(jsonPath("$.items[0].documentoComparado").value(false))
                .andExpect(jsonPath("$.proximoDespuesDeId").value(CRIBADO.toString()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo).doesNotContain(PERSONA.toString());
        mvc.perform(get("/cribados/personas?situacion=POR_LIBERAR").with(Sesiones.como("X", "CRIBADO_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proximoDespuesDeId").doesNotExist());
        verify(consultas).bandeja(eq(Situacion.POR_LIBERAR), eq(Optional.empty()), eq(Optional.empty()), eq(25), any());
    }

    @Test
    @DisplayName("una situacion fuera del contrato, o ninguna, es 400")
    void situacionInvalida() throws Exception {
        for (String ruta : List.of("/cribados/personas?situacion=TODAS", "/cribados/personas")) {
            mvc.perform(get(ruta).with(Sesiones.como("X", "CRIBADO_VER"))).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("el detalle distingue «no se pudo comparar» de «sin coincidencias», y quien solo ve no puede decidir")
    void detalle() throws Exception {
        when(consultas.detalle(eq(CRIBADO), eq(false), any()))
                .thenReturn(Optional.of(new Detalle(
                        cribado(Situacion.POR_RESOLVER), Optional.empty(), Optional.empty(), false, false)));
        when(consultas.detalle(eq(CRIBADO), eq(true), any()))
                .thenReturn(Optional.of(new Detalle(
                        cribado(Situacion.POR_RESOLVER),
                        Optional.of("Persona Sintetica"),
                        Optional.of(List.of(new ConLaLista(
                                "persona sintetica",
                                Comparacion.MISMO_NUMERO,
                                Optional.empty(),
                                Cotejo.Fuerza.FUERTE))),
                        true,
                        false)));
        mvc.perform(get("/cribados/personas/" + CRIBADO).with(Sesiones.como("X", "CRIBADO_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coincidencias").doesNotExist())
                .andExpect(jsonPath("$.nombre").doesNotExist())
                .andExpect(jsonPath("$.puedeResolver").value(false));
        mvc.perform(get("/cribados/personas/" + CRIBADO).with(Sesiones.como("X", "CRIBADO_VER", "CRIBADO_RESOLVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coincidencias[0].documento").value("MISMO_NUMERO"))
                .andExpect(jsonPath("$.coincidencias[0].fecha").value("SIN_DATO"))
                .andExpect(jsonPath("$.puedeResolver").value(true));
    }

    @Test
    @DisplayName("lo que no existe, lo propio y lo de quien tiene parte son el mismo 404")
    void noExiste() throws Exception {
        when(consultas.detalle(any(), any(Boolean.class), any())).thenReturn(Optional.empty());
        mvc.perform(get("/cribados/personas/" + CRIBADO).with(Sesiones.como("X", "CRIBADO_VER")))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {"PARTICIPANTE", "SERVICIO_PUBLICIDAD", "SOPORTE", "OFICIAL_CUMPLIMIENTO", "ADMIN_PLATAFORMA"})
    @DisplayName("sin el permiso, 403; sin sesion, 401")
    void otrosNo(String rol) throws Exception {
        for (String ruta : List.of(BANDEJA, "/cribados/personas/" + CRIBADO)) {
            mvc.perform(get(ruta).with(Sesiones.como(rol))).andExpect(status().isForbidden());
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(consultas);
    }
}
