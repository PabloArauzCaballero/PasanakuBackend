package bo.aportaya.auditoria.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CatalogoDeServiciosVigente;
import bo.aportaya.auditoria.aplicacion.ConsultarFichaDeServicio;
import bo.aportaya.auditoria.dominio.DisponibilidadDelServicio;
import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import bo.aportaya.auditoria.dominio.SaludDeServicio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * sistemas/servicios · the service card over HTTP: every catalogue field travels, the SLO verdict travels next to a
 * negative budget, an unmeasured service has no verdict, an unknown id is 404, and the card does not reach someone
 * without the systems board. 401 without a session is covered by {@code SeguridadWebTest}, which sweeps every route.
 */
@PruebaWeb(IndicadoresController.class)
class FichaDeServicioWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarFichaDeServicio fichas;

    // The rest of the controller's collaborators: not called here.
    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.SaludDeServicios salud;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarIncidentesOperativos consultarIncidentes;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.OutboxPorServicio outboxPorServicio;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarCatalogoDeDatos consultarCatalogo;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU98PublicarTablero cu98;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.EndpointsDelDia endpointsDelDia;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CatalogoDeDatosVigente catalogoDeDatos;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU130GobernarFichaDeTabla cu130;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU131RevisarColumna cu131;

    private static final CatalogoDeServiciosVigente.Servicio KYC = new CatalogoDeServiciosVigente.Servicio(
            "kyc",
            "Servicio kyc",
            "Expediente de identidad.",
            null,
            "Java 21",
            List.of("Java 21", "Spring Boot 3.5.16", "jOOQ 3.20.5", "Outbox → Kafka"),
            "kyc",
            "svc_kyc",
            List.of("/kyc"),
            new CatalogoDeServiciosVigente.Contrato(
                    "servicios/kyc/src/main/resources/openapi/kyc.yaml", "kyc", "1.1.0", "Servicio kyc.", 14),
            Map.of("esquema", "README.md"));

    @Test
    @DisplayName("ficha · ARRIBA con presupuesto -500: viaja el veredicto SLO incumplido junto a todo el catálogo")
    void conSloIncumplido() throws Exception {
        when(fichas.de(eq("kyc"), any()))
                .thenReturn(Optional.of(new ConsultarFichaDeServicio.Ficha(
                        KYC,
                        Optional.of(new SaludDeServicio("kyc", SaludDeServicio.Estado.ARRIBA, Optional.of(7L))),
                        Optional.of(new DisponibilidadDelServicio("kyc", 1_000, 970, Optional.empty())),
                        new BigDecimal("99.5"),
                        List.of(incidente()))));

        mvc.perform(get("/indicadores/operacion/servicios/kyc")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("kyc"))
                .andExpect(jsonPath("$.lenguaje").value("Java 21"))
                .andExpect(jsonPath("$.stack[3]").value("Outbox → Kafka"))
                .andExpect(jsonPath("$.esquema").value("kyc"))
                .andExpect(jsonPath("$.rolDeBase").value("svc_kyc"))
                .andExpect(jsonPath("$.prefijos[0]").value("/kyc"))
                .andExpect(jsonPath("$.contrato.version").value("1.1.0"))
                .andExpect(jsonPath("$.contrato.rutas").value(14))
                .andExpect(jsonPath("$.modulo").doesNotExist())
                .andExpect(jsonPath("$.fuentes.esquema").value("README.md"))
                .andExpect(jsonPath("$.salud.estado").value("ARRIBA"))
                .andExpect(jsonPath("$.salud.disponibilidad30d").value("97.00"))
                .andExpect(jsonPath("$.salud.presupuestoErrorRestante").value("-500.0"))
                .andExpect(jsonPath("$.objetivoSlo").value("99.5"))
                .andExpect(jsonPath("$.sloIncumplido").value(true))
                .andExpect(jsonPath("$.incidentes[0].codigo").value("INC-1"))
                .andExpect(jsonPath("$.incidentes[0].severidad").value("SEV2"));
    }

    @Test
    @DisplayName("ficha · sin nada medido ni sondeado: sin salud y sin veredicto, no un falso «cumple»")
    void sinMedicion() throws Exception {
        when(fichas.de(eq("kyc"), any()))
                .thenReturn(Optional.of(new ConsultarFichaDeServicio.Ficha(
                        KYC, Optional.empty(), Optional.empty(), new BigDecimal("99.5"), List.of())));

        mvc.perform(get("/indicadores/operacion/servicios/kyc")
                        .with(Sesiones.como("AUDITOR_INTERNO", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.salud").doesNotExist())
                .andExpect(jsonPath("$.sloIncumplido").doesNotExist())
                .andExpect(jsonPath("$.incidentes").isEmpty());
    }

    @Test
    @DisplayName("ficha · un id que no está en el catálogo: 404")
    void desconocido() throws Exception {
        when(fichas.de(eq("no-existe"), any())).thenReturn(Optional.empty());
        mvc.perform(get("/indicadores/operacion/servicios/no-existe")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("ficha · 403 con el permiso de otro tablero, sin consultar nada")
    void otroTablero() throws Exception {
        mvc.perform(get("/indicadores/operacion/servicios/kyc")
                        .with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fichas);
    }

    private static IncidenteOperativo incidente() {
        return new IncidenteOperativo(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                "INC-1",
                "Sintetico: readiness intermitente",
                "SEV2",
                "kyc",
                "RESUELTO",
                OffsetDateTime.parse("2026-12-10T10:00:00Z"),
                Optional.of(OffsetDateTime.parse("2026-12-10T11:00:00Z")),
                0);
    }
}
