package bo.aportaya.organizador.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.organizador.aplicacion.CU90ConsultarBandeja;
import bo.aportaya.organizador.aplicacion.CU90HabilitacionBasica;
import bo.aportaya.organizador.aplicacion.CU90PostularOrganizador;
import bo.aportaya.organizador.aplicacion.CU90ResolverHabilitacion;
import bo.aportaya.organizador.aplicacion.CU91FirmarContrato;
import bo.aportaya.organizador.aplicacion.CU92EvaluarDesempeno;
import bo.aportaya.organizador.aplicacion.CU93SancionarOrganizador;
import bo.aportaya.organizador.aplicacion.ConsultarHabilitacion;
import bo.aportaya.organizador.aplicacion.MonedaQueNoCoincide;
import bo.aportaya.organizador.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Contrato 1.1.0 de organizador (EJEC-7b, B-10, regla 91.1.2): la {@code moneda} al lado del limite de monto de la
 * habilitacion (CU-90) y del limite del nivel que trae la evaluacion (CU-92). La matriz de permisos de estas rutas
 * vive en {@code OrganizadoresControllerWebTest} y {@code SeguridadWebTest}; aca, la forma del JSON y los rechazos de
 * moneda.
 */
@PruebaWeb(OrganizadoresController.class)
class OrganizadorMonedaWebTest {

    private static final UUID ORGANIZADOR = UUID.fromString("b8000000-0000-4000-8000-000000000001");
    private static final UUID EVALUACION = UUID.fromString("b8000000-0000-4000-8000-000000000006");

    private static final String EVALUACION_JSON =
            """
            {"periodo":"2026-10",
             "metricas":[{"codigo":"FINALIZACION","valor":"10.00","meta":"90.00","peso":"1.000","mayorEsMejor":true}],
             "morosidad":"40.00","tasaFinalizacion":"10.00","satisfaccion":"1.00","tiempoRespuestaHoras":"48.00",
             "incidenciasAbiertas":3,"coberturasConsumidas":1,"limiteDeGruposDelNivel":1,
             "limiteDeMontoDelNivel":"40000.00"%s}
            """;

    @Autowired
    private MockMvc mvc;

    // Comparten controlador; solo `habilitaciones` y `cu92` se llaman aca.
    @MockitoBean
    private ConsultarHabilitacion habilitaciones;

    @MockitoBean
    private CU90PostularOrganizador cu90;

    @MockitoBean
    private CU91FirmarContrato cu91;

    @MockitoBean
    private CU92EvaluarDesempeno cu92;

    @MockitoBean
    private CU93SancionarOrganizador cu93;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @MockitoBean
    private CU90ResolverHabilitacion resolverHabilitacion;

    @MockitoBean
    private CU90ConsultarBandeja consultarBandeja;

    @MockitoBean
    private CU90HabilitacionBasica habilitacionBasica;

    private ResultActions evaluar(String monedaJson) throws Exception {
        return mvc.perform(post("/organizadores/{id}/evaluaciones", ORGANIZADOR)
                .with(Sesiones.como("ADMIN_PLATAFORMA", "ADMIN_PLATAFORMA"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(EVALUACION_JSON.formatted(monedaJson)));
    }

    private ResultActions consultarHabilitacion() throws Exception {
        return mvc.perform(
                get("/organizadores/{id}/habilitacion", ORGANIZADOR).with(Sesiones.como("ORGANIZADOR", "GRUPO_CREAR")));
    }

    private void evaluacionNueva() {
        when(cu92.evaluar(any(), any()))
                .thenReturn(new CU92EvaluarDesempeno.SalidaEvaluacion(
                        EVALUACION, "ESTANDAR", "APRENDIZ", new BigDecimal("14.44"), true));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"BOB", "USD"})
    @DisplayName("CU-90 · la habilitación trae la moneda guardada de su límite de monto")
    void habilitacionConMoneda(String moneda) throws Exception {
        when(habilitaciones.ejecutar(any(), any()))
                .thenReturn(new ConsultarHabilitacion.Habilitacion(
                        true, "APRENDIZ", 1, new BigDecimal("40000.00"), moneda, 0));

        consultarHabilitacion()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limiteDeMonto").value("40000.00"))
                .andExpect(jsonPath("$.moneda").value(moneda));
    }

    @Test
    @DisplayName("CU-90 · una habilitación sin moneda declarada trae moneda null, presente y no inventada")
    void habilitacionSinMoneda() throws Exception {
        when(habilitaciones.ejecutar(any(), any()))
                .thenReturn(new ConsultarHabilitacion.Habilitacion(
                        true, "APRENDIZ", 2, new BigDecimal("30000.00"), null, 0));

        consultarHabilitacion()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moneda").hasJsonPath())
                .andExpect(jsonPath("$.moneda").isEmpty());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"BOB", "USD"})
    @DisplayName("CU-92 · la moneda opcional del límite del nivel llega al caso de uso tal cual")
    void laMonedaDelLimiteLlega(String moneda) throws Exception {
        evaluacionNueva();

        evaluar(",\"moneda\":\"" + moneda + "\"").andExpect(status().isCreated());

        var capturada = ArgumentCaptor.forClass(CU92EvaluarDesempeno.EntradaEvaluacion.class);
        verify(cu92).evaluar(capturada.capture(), any());
        assertThat(capturada.getValue().moneda()).isEqualTo(moneda);
        assertThat(capturada.getValue().limiteDeMontoDelNivel()).isEqualByComparingTo("40000.00");
    }

    @Test
    @DisplayName("CU-92 · sin moneda la evaluación es la de 1.0.0: al caso de uso llega null")
    void sinMonedaLlegaNull() throws Exception {
        evaluacionNueva();

        evaluar("").andExpect(status().isCreated());

        var capturada = ArgumentCaptor.forClass(CU92EvaluarDesempeno.EntradaEvaluacion.class);
        verify(cu92).evaluar(capturada.capture(), any());
        assertThat(capturada.getValue().moneda()).isNull();
    }

    @Test
    @DisplayName("CU-92 · 400 AP-VAL-01 en el campo moneda cuando contradice la guardada del organizador")
    void monedaQueContradiceLaGuardada() throws Exception {
        when(cu92.evaluar(any(), any()))
                .thenThrow(new MonedaQueNoCoincide(
                        "moneda", "La moneda del limite del nivel (BOB) no es la del organizador (USD)."));

        evaluar(",\"moneda\":\"BOB\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle.moneda")
                        .value("La moneda del limite del nivel (BOB) no es la del organizador (USD)."));
    }

    @Test
    @DisplayName("CU-92 · 400: una moneda que el contrato no enumera no llega al caso de uso")
    void monedaFueraDelContrato() throws Exception {
        evaluar(",\"moneda\":\"EUR\"").andExpect(status().isBadRequest());
        verifyNoInteractions(cu92);
    }
}
