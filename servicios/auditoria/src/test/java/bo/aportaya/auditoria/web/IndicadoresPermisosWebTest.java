package bo.aportaya.auditoria.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Tableros · quien entra y que le pide el servidor segun su permiso y su cargo: la pestaña del backoffice no decide nada. */
@PruebaWeb(IndicadoresController.class)
class IndicadoresPermisosWebTest {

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
    private bo.aportaya.auditoria.aplicacion.DescargarTablero descargarTablero;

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

    @ParameterizedTest(name = "{0} con los codigos {1} {2}: {3}")
    @CsvSource({
        "BACKOFFICE, TESORERIA, TABLERO_FINANCIERO_VER, LIBRO",
        "OPERADOR, CONTABILIDAD, TABLERO_CONTABILIDAD_VER, LIBRO",
        "BACKOFFICE, AUDITOR_READONLY, AUDITORIA_LEER, LIBRO",
        "BACKOFFICE, RISK_ANALYST, TABLERO_FINANCIERO_VER, AREAS",
        "BACKOFFICE, EXECUTIVE_READONLY, AUDITORIA_LEER, AREAS",
        "BACKOFFICE, SUPER_ADMIN, AUDITORIA_LEER, AREAS",
        "OPERADOR, DIRECCION, AUDITORIA_LEER, AREAS",
        "BACKOFFICE, TESORERIA_LEER, TABLERO_FINANCIERO_VER, AREAS"
    })
    @DisplayName("tableros · token real: el cargo viaja entre los permisos; fuera de la lista no se ve el libro")
    void publicoConTokenReal(String rol, String cargo, String permiso, Publico esperado) throws Exception {
        when(cu98.ejecutar(any(), any(), any(), any()))
                .thenReturn(new CU98PublicarTablero.SalidaTablero(
                        "2026-09", "GLOBAL", Optional.empty(), false, List.of(), List.of()));
        mvc.perform(get("/indicadores")
                        .param("periodo", "2026-09")
                        .param("dimension", "GLOBAL")
                        .with(Sesiones.como(rol, cargo, permiso)))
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
    @DisplayName("tableros · TABLERO_FINANCIERO_VER entra y el servidor le pide SOLO Tesorería, Contabilidad y Riesgos")
    void financiero() throws Exception {
        assertThat(familiasPedidasCon("TESORERIA", "TABLERO_FINANCIERO_VER"))
                .containsExactlyInAnyOrder("Tesorería", "Contabilidad", "Riesgos");
    }

    @Test
    @DisplayName("tableros · TABLERO_COMERCIAL_VER entra y el servidor le pide SOLO Comercial")
    void comercial() throws Exception {
        assertThat(familiasPedidasCon("COMERCIAL", "TABLERO_COMERCIAL_VER")).containsExactly("Comercial");
    }

    @Test
    @DisplayName("tableros · TABLERO_SISTEMAS_VER entra y el servidor le pide SOLO Plataforma")
    void sistemas() throws Exception {
        assertThat(familiasPedidasCon("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER"))
                .containsExactly("Plataforma");
    }

    @Test
    @DisplayName("tableros · la descarga pide las mismas areas y publicacion que la pantalla, no todas")
    void descargaRespetaLasAreas() throws Exception {
        when(descargarTablero.ejecutar(any(), any(), any(), any(), any())).thenReturn(new byte[0]);
        mvc.perform(get("/indicadores/archivo")
                        .param("periodo", "2026-09")
                        .param("formato", "CSV")
                        .with(Sesiones.como("BACKOFFICE", "TABLERO_SOPORTE_VER")))
                .andExpect(status().isOk());
        verify(descargarTablero)
                .ejecutar(eq("2026-09"), any(), any(), eq(java.util.Set.of("Soporte")), eq(Publico.AREAS));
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
