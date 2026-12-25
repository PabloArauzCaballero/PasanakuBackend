package bo.aportaya.auditoria.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.dominio.VisibilidadDeIndicador.MotivoOculto;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-98 · el tablero de indicadores.
 *
 * <p>Tres cosas que solo se ven en la respuesta HTTP: que <b>provisorio</b> viaje
 * marcado como tal —un número que todavía puede cambiar y no lo dice es un número que
 * alguien va a citar en un comité—, que un indicador suprimido por privacidad viaje
 * <b>sin valor</b>, y que las cifras salgan como cadena decimal.
 */
@PruebaWeb(IndicadoresController.class)
class IndicadoresControllerWebTest {

    @Autowired
    private MockMvc mvc;

    // Catalogo de datos · H2: comparte controlador; no se llama aca.

    // Sistemas › Incidentes: comparte controlador; no se llama aca.

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarIncidentesOperativos consultarIncidentes;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.OutboxPorServicio outboxPorServicio;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarCatalogoDeDatos consultarCatalogo;

    @MockitoBean
    private CU98PublicarTablero cu98;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.EndpointsDelDia endpointsDelDia;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CatalogoDeDatosVigente catalogoDeDatos;

    // operacion/estado comparte controlador: no se llama aca.
    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.SaludDeServicios saludDeServicios;

    // CU-130: el mismo controlador guarda la ficha de gobierno.
    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU130GobernarFichaDeTabla cu130;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU131RevisarColumna cu131;

    private static CU98PublicarTablero.Indicador indicador(
            String codigo, Optional<BigDecimal> valor, boolean suprimido, boolean provisorio) {
        return new CU98PublicarTablero.Indicador(
                codigo,
                "Tasa de mora",
                valor,
                "PORCENTAJE",
                Optional.of(new BigDecimal("5.00")),
                Optional.of(false),
                Optional.of(new BigDecimal("0.75")),
                List.of(new CU98PublicarTablero.PuntoDeSerie("2025-12", new BigDecimal("6.10"), "v1")),
                suprimido ? Optional.of(MotivoOculto.POCAS_PERSONAS) : Optional.empty(),
                suprimido ? Optional.empty() : Optional.of(240),
                30,
                provisorio,
                "RIESGO",
                "Responsable de riesgos",
                "v3",
                false,
                OffsetDateTime.of(2026, 2, 1, 6, 0, 0, 0, ZoneOffset.UTC));
    }

    private org.springframework.test.web.servlet.ResultActions pedir(String periodo, String dimension)
            throws Exception {
        return mvc.perform(get("/indicadores")
                .param("periodo", periodo)
                .param("dimension", dimension)
                .with(Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER")));
    }

    @Test
    @DisplayName("CU-98 · 200 con las cifras como cadena decimal y lo provisorio marcado")
    void caminoFeliz() throws Exception {
        when(cu98.ejecutar(any(), any(), any(), any()))
                .thenReturn(new CU98PublicarTablero.SalidaTablero(
                        "2026-01",
                        "GLOBAL",
                        Optional.empty(),
                        true,
                        List.of(indicador("MORA_30", Optional.of(new BigDecimal("6.85")), false, true)),
                        List.of()));

        pedir("2026-01", "GLOBAL")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo").value("2026-01"))
                // Un tablero provisorio que no lo dice es el que alguien cita en un
                // comité como si fuera definitivo.
                .andExpect(jsonPath("$.provisorio").value(true))
                .andExpect(jsonPath("$.indicadores[0].codigo").value("MORA_30"))
                .andExpect(jsonPath("$.indicadores[0].valor").value("6.85"))
                .andExpect(jsonPath("$.indicadores[0].definicionVersion").value("v3"))
                .andExpect(jsonPath("$.indicadores[0].duenoFamilia").value("Responsable de riesgos"));
    }

    @Test
    @DisplayName("CU-98 · un indicador suprimido por privacidad viaja SIN valor y sin casos")
    void supresionPorMinimoDeCasos() throws Exception {
        when(cu98.ejecutar(any(), any(), any(), any()))
                .thenReturn(new CU98PublicarTablero.SalidaTablero(
                        "2026-01",
                        "POR_GRUPO",
                        Optional.empty(),
                        false,
                        List.of(indicador("MORA_30", Optional.empty(), true, false)),
                        List.of()));

        pedir("2026-01", "POR_GRUPO")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores[0].suprimidoPorPrivacidad").value(true))
                .andExpect(jsonPath("$.indicadores[0].motivoOculto").value("POCAS_PERSONAS"))
                // Con pocos casos, publicar el valor identifica a la persona. Que el
                // campo no exista es la supresión; mandarlo en cero sería publicarlo.
                .andExpect(jsonPath("$.indicadores[0].valor").doesNotExist())
                .andExpect(jsonPath("$.indicadores[0].casos").doesNotExist())
                .andExpect(jsonPath("$.indicadores[0].minimoCasos").value(30));
    }

    @Test
    @DisplayName("CU-98 · sin periodosDeSerie, la serie tiene el largo por omisión")
    void largoDeSeriePorOmision() throws Exception {
        when(cu98.ejecutar(any(), any(), any(), any()))
                .thenReturn(new CU98PublicarTablero.SalidaTablero(
                        "2026-01", "GLOBAL", Optional.empty(), false, List.of(), List.of()));

        pedir("2026-01", "GLOBAL").andExpect(status().isOk());

        var capturada = ArgumentCaptor.forClass(CU98PublicarTablero.EntradaTablero.class);
        verify(cu98).ejecutar(capturada.capture(), any(), any(), any());
        org.assertj.core.api.Assertions.assertThat(capturada.getValue().periodosDeSerie())
                .isEqualTo(6);
        org.assertj.core.api.Assertions.assertThat(capturada.getValue().dimensionId())
                .isEmpty();
    }

    @ParameterizedTest(name = "dimension fuera del contrato: «{0}»")
    @ValueSource(strings = {"POR_USUARIO", "global", "TODO"})
    @DisplayName("CU-98 · el enum de un parametro de CONSULTA no lo aplica el borde: llega crudo al caso de uso")
    void elEnumDeConsultaNoSeAplicaEnElBorde(String dimension) throws Exception {
        // Hallazgo, fijado a proposito. `dimension` esta declarada con enum en el
        // OpenAPI, pero el generador la produce como `String` con `@NotNull` y nada
        // mas: a diferencia de un enum del CUERPO —que si se rechaza con 400—, este
        // llega crudo. Rechazarlo es responsabilidad del caso de uso.
        //
        // La prueba pina ese reparto. Si algun dia el generador empieza a validarlo,
        // esta prueba falla y hay que decidir a proposito quien rechaza, en vez de
        // descubrirlo cuando un valor invalido llegue a una consulta.
        when(cu98.ejecutar(any(), any(), any(), any()))
                .thenReturn(new CU98PublicarTablero.SalidaTablero(
                        "2026-01", "GLOBAL", Optional.empty(), false, List.of(), List.of()));

        pedir("2026-01", dimension).andExpect(status().isOk());

        var capturada = ArgumentCaptor.forClass(CU98PublicarTablero.EntradaTablero.class);
        verify(cu98).ejecutar(capturada.capture(), any(), any(), any());
        org.assertj.core.api.Assertions.assertThat(capturada.getValue().dimension())
                .as("el valor llega sin tocar, para que el caso de uso pueda rechazarlo")
                .isEqualTo(dimension);
    }

    @Test
    @DisplayName("CU-98 · 400: sin periodo, que el contrato exige")
    void faltaElPeriodo() throws Exception {
        mvc.perform(get("/indicadores")
                        .param("dimension", "GLOBAL")
                        .with(Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu98);
    }

    @ParameterizedTest(name = "{0} con {1}: {2}")
    @CsvSource({
        "TESORERIA, TABLERO_FINANCIERO_VER, LIBRO",
        "CONTABILIDAD, AUDITORIA_LEER, LIBRO",
        "AUDITOR_INTERNO, AUDITORIA_LEER, LIBRO",
        "EXECUTIVE_READONLY, AUDITORIA_LEER, AREAS",
        "RISK_ANALYST, TABLERO_FINANCIERO_VER, AREAS",
        "SUPER_ADMIN, AUDITORIA_LEER, AREAS"
    })
    @DisplayName("tableros · los importes del día son para quien ya ve el libro; el cargo manda, no el permiso")
    void publicoSegunElCargo(String rol, String permiso, Publico esperado) throws Exception {
        when(cu98.ejecutar(any(), any(), any(), any()))
                .thenReturn(new CU98PublicarTablero.SalidaTablero(
                        "2026-09", "GLOBAL", Optional.empty(), false, List.of(), List.of()));
        mvc.perform(get("/indicadores")
                        .param("periodo", "2026-09")
                        .param("dimension", "GLOBAL")
                        .with(Sesiones.como(rol, permiso)))
                .andExpect(status().isOk());
        verify(cu98).ejecutar(any(), any(), any(), eq(esperado));
    }

    @SuppressWarnings("unchecked")
    private java.util.Set<String> familiasPedidasCon(String rol, String permiso) throws Exception {
        when(cu98.ejecutar(any(), any(), any(), any()))
                .thenReturn(new CU98PublicarTablero.SalidaTablero(
                        "2026-09", "GLOBAL", Optional.empty(), false, List.of(), List.of()));
        mvc.perform(get("/indicadores")
                        .param("periodo", "2026-09")
                        .param("dimension", "GLOBAL")
                        .with(Sesiones.como(rol, permiso)))
                .andExpect(status().isOk());
        var familias = ArgumentCaptor.forClass(java.util.Set.class);
        verify(cu98).ejecutar(any(), any(), familias.capture(), any());
        return familias.getValue();
    }

    @Test
    @DisplayName("tableros · TABLERO_FINANCIERO_VER entra y el servidor le pide SOLO finanzas y riesgo")
    void financiero() throws Exception {
        assertThat(familiasPedidasCon("TESORERIA", "TABLERO_FINANCIERO_VER"))
                .containsExactlyInAnyOrder("FINANZAS", "RIESGO");
    }

    @Test
    @DisplayName("tableros · TABLERO_COMERCIAL_VER entra y el servidor le pide SOLO negocio")
    void comercial() throws Exception {
        assertThat(familiasPedidasCon("COMERCIAL", "TABLERO_COMERCIAL_VER")).containsExactly("NEGOCIO");
    }

    @Test
    @DisplayName("tableros · TABLERO_SISTEMAS_VER entra y el servidor le pide SOLO operacion")
    void sistemas() throws Exception {
        assertThat(familiasPedidasCon("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER"))
                .containsExactly("OPERACION");
    }

    @Test
    @DisplayName("tableros · 403 sin ningún permiso de tablero ni AUDITORIA_LEER")
    void sinPermiso() throws Exception {
        mvc.perform(get("/indicadores")
                        .param("periodo", "2026-09")
                        .param("dimension", "GLOBAL")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("tableros · sistemas: con TABLERO_SISTEMAS_VER, 200 con la ruta plantilla y el p95 como cadena")
    void endpointsConPermiso() throws Exception {
        when(endpointsDelDia.consultar(25))
                .thenReturn(new bo.aportaya.auditoria.aplicacion.EndpointsDelDia.Salida(
                        java.time.Instant.parse("2026-10-16T04:00:00Z"),
                        java.time.Instant.parse("2026-10-16T18:00:00Z"),
                        true,
                        List.of(new bo.aportaya.auditoria.aplicacion.EndpointsDelDia.Endpoint(
                                "grupos", "GET", "/grupos/{id}", 300, 0, 1, Optional.of(new BigDecimal("120.50"))))));

        mvc.perform(get("/indicadores/operacion/endpoints")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fuenteDisponible").value(true))
                .andExpect(jsonPath("$.endpoints[0].ruta").value("/grupos/{id}"))
                .andExpect(jsonPath("$.endpoints[0].p95Ms").value("120.50"));
    }

    @Test
    @DisplayName("tableros · sistemas: 403 con un permiso de otro tablero")
    void endpointsSinPermiso() throws Exception {
        mvc.perform(get("/indicadores/operacion/endpoints").with(Sesiones.como("COMERCIAL", "TABLERO_COMERCIAL_VER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("tableros · sistemas: 400 con un límite fuera de rango (máximo 100)")
    void endpointsLimiteInvalido() throws Exception {
        mvc.perform(get("/indicadores/operacion/endpoints")
                        .param("limite", "101")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isBadRequest());
    }
}
