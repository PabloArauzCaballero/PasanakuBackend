package bo.aportaya.transparencia.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque;
import bo.aportaya.transparencia.aplicacion.CU74EvaluarInsignias;
import bo.aportaya.transparencia.aplicacion.CU75EmitirCertificado;
import bo.aportaya.transparencia.aplicacion.CU76PublicarResena;
import bo.aportaya.transparencia.aplicacion.CU97EvaluarRiesgo;
import bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa;
import bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa.ConteoDeEtapa;
import bo.aportaya.transparencia.aplicacion.ConsultarEtapasDePersonas;
import bo.aportaya.transparencia.aplicacion.ConsultarPerfilEnGrupo;
import bo.aportaya.transparencia.aplicacion.ConsultarPuntaje;
import bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo;
import bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo.PorTipo;
import bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo.Resumen;
import bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo.Totales;
import bo.aportaya.transparencia.aplicacion.ListarEtapas;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * D10 (Pablo, 2026-12-08): el CONTRATO HTTP de los dos agregados. Lo que se prueba es la forma de la respuesta (solo
 * conteos, nada que identifique a una persona) y la guardia (401 sin token, 403 a quien no es integrante). Los casos de
 * uso van doblados: es un test de contrato con la capa de aplicacion mockeada, no prueba persistencia (esa la prueba
 * {@code AgregadosRepositorioTest} contra PostgreSQL real).
 */
@PruebaWeb(ReputacionController.class)
@MockitoBean(
        types = {
            bo.aportaya.transparencia.aplicacion.ConsultarCalificacionesParaOrden.class,
            CU70RegistrarEventoReputacion.class,
            CU71RecalcularPuntaje.class,
            CU72SellarBloque.class,
            CU74EvaluarInsignias.class,
            CU75EmitirCertificado.class,
            CU76PublicarResena.class,
            CU97EvaluarRiesgo.class,
            ConsultarPerfilEnGrupo.class,
            ConsultarEtapasDePersonas.class,
            ConsultarPuntaje.class,
            ListarEtapas.class
        })
@DisplayName("Agregados de reputación (D10) — conteo por etapa y resumen de cierre")
class AgregadosWebTest {

    private static final UUID GRUPO = UUID.fromString("a1000000-0000-4000-8000-000000000001");
    private static final String DISTRIBUCION = "/reputacion/etapas/distribucion";
    private static final String CIERRE = "/reputacion/grupos/{g}/resumen-de-cierre";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarDistribucionPorEtapa distribucion;

    @MockitoBean
    private ConsultarResumenDeCierreDeGrupo cierre;

    @Test
    @DisplayName("distribución · 200: una fila por etapa con su cantidad, y ningún campo que identifique a alguien")
    void distribucionCorrecta() throws Exception {
        when(distribucion.ejecutar(any()))
                .thenReturn(List.of(
                        new ConteoDeEtapa("RECUPERACION", "En recuperación", (short) 0, 1),
                        new ConteoDeEtapa("INICIAL", "Etapa 1 · Inicial", (short) 1, 0),
                        new ConteoDeEtapa("PILAR", "Etapa 10 · Pilar", (short) 10, 7)));

        String cuerpo = mvc.perform(get(DISTRIBUCION).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].codigo").value("RECUPERACION"))
                .andExpect(jsonPath("$[0].orden").value(0))
                .andExpect(jsonPath("$[0].personas").value(1))
                .andExpect(jsonPath("$[1].personas").value(0))
                .andExpect(jsonPath("$[2].codigo").value("PILAR"))
                .andExpect(jsonPath("$[2].personas").value(7))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo).doesNotContain("usuarioId").doesNotContain("puntaje");
    }

    @Test
    @DisplayName("distribución · límite: sin modelo vigente responde lista vacía, no un error")
    void distribucionVacia() throws Exception {
        when(distribucion.ejecutar(any())).thenReturn(List.of());
        mvc.perform(get(DISTRIBUCION).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("distribución · inválido: sin token es 401 y el caso no se llama")
    void distribucionSinToken() throws Exception {
        mvc.perform(get(DISTRIBUCION)).andExpect(status().isUnauthorized());
        verifyNoInteractions(distribucion);
    }

    @Test
    @DisplayName("distribución · inválido: un rol que no es de persona (servicio sin permiso) es 403")
    void distribucionRolInsuficiente() throws Exception {
        mvc.perform(get(DISTRIBUCION).with(Sesiones.como("SERVICIO_ENTREGAS")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(distribucion);
    }

    @Test
    @DisplayName("cierre · 200: solo conteos agregados y por tipo; sin ids de persona")
    void cierreCorrecto() throws Exception {
        when(cierre.ejecutar(eq(GRUPO), any()))
                .thenReturn(new Resumen(
                        GRUPO,
                        new Totales(4, 3, 1, 2),
                        List.of(new PorTipo("APORTE_PUNTUAL", 2), new PorTipo("GRUPO_COMPLETADO", 1))));

        String cuerpo = mvc.perform(get(CIERRE, GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grupoId").value(GRUPO.toString()))
                .andExpect(jsonPath("$.hechosRegistrados").value(4))
                .andExpect(jsonPath("$.hechosQueSumaron").value(3))
                .andExpect(jsonPath("$.hechosQueRestaron").value(1))
                .andExpect(jsonPath("$.personasConHechos").value(2))
                .andExpect(jsonPath("$.porTipo[0].tipo").value("APORTE_PUNTUAL"))
                .andExpect(jsonPath("$.porTipo[0].cantidad").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(cuerpo).doesNotContain("usuarioId").doesNotContain("puntaje").doesNotContain("monto");
    }

    @Test
    @DisplayName("cierre · límite: un grupo sin hechos responde ceros y porTipo vacío")
    void cierreSinHechos() throws Exception {
        when(cierre.ejecutar(eq(GRUPO), any()))
                .thenReturn(new Resumen(GRUPO, new Totales(0, 0, 0, 0), List.of()));
        mvc.perform(get(CIERRE, GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hechosRegistrados").value(0))
                .andExpect(jsonPath("$.porTipo.length()").value(0));
    }

    @Test
    @DisplayName("cierre · 403: quien no es integrante del grupo (o no se pudo comprobar) no ve nada")
    void cierreNoIntegrante() throws Exception {
        when(cierre.ejecutar(eq(GRUPO), any())).thenThrow(new AccessDeniedException("no es integrante"));
        mvc.perform(get(CIERRE, GRUPO).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("cierre · 401 sin token y 400 con un grupoId que no es UUID; el caso no se llama")
    void cierreInvalido() throws Exception {
        mvc.perform(get(CIERRE, GRUPO)).andExpect(status().isUnauthorized());
        mvc.perform(get("/reputacion/grupos/no-es-un-uuid/resumen-de-cierre").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cierre);
    }

    @Test
    @DisplayName("cierre · otro rol de servicio sin permiso de participante es 403 y no se pregunta nada")
    void cierreRolInsuficiente() throws Exception {
        mvc.perform(get(CIERRE, GRUPO).with(Sesiones.como("SERVICIO_ENTREGAS")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cierre);
    }
}
