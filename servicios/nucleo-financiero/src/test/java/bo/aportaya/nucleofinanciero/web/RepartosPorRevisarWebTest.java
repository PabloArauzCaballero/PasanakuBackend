package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRepartos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria;
import bo.aportaya.nucleofinanciero.dominio.CierrePorRevisar;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Espera;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Tipo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-215 · los pagos que esperan, para Tesoreria, por HTTP. */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {ConsultarTesoreria.class, CierreDiarioDesdeContabilidad.class, CU13LiberarRetencionDelMercado.class})
class RepartosPorRevisarWebTest {

    private static final UUID REPARTO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000081");
    private static final UUID PERSONA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000082");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarRepartos repartos;

    private static ConsultarRepartos.Pagina una() {
        return new ConsultarRepartos.Pagina(
                List.of(new PagoDeReparto(
                        REPARTO,
                        UUID.fromString("eeeeeeee-0000-4000-8000-000000000083"),
                        Tipo.DEVOLUCION,
                        UUID.fromString("eeeeeeee-0000-4000-8000-000000000084"),
                        PERSONA,
                        Dinero.de("100.00", Moneda.BOB),
                        "PENDIENTE",
                        Optional.of(Espera.SIN_BILLETERA),
                        OffsetDateTime.parse("2026-12-25T12:00:00Z"),
                        Optional.empty())),
                Optional.of(REPARTO));
    }

    @Test
    @DisplayName("repartos por revisar · Tesoreria ve a quien, cuanto y por que espera")
    void listar() throws Exception {
        when(repartos.porRevisar(any(), eq(20), any(), any())).thenReturn(una());
        mvc.perform(get("/contabilidad/repartos").with(Sesiones.como("TESORERIA", "TESORERIA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].usuarioId").value(PERSONA.toString()))
                .andExpect(jsonPath("$.items[0].tipo").value("DEVOLUCION"))
                .andExpect(jsonPath("$.items[0].motivoDeEspera").value("SIN_BILLETERA"));
    }

    @Test
    @DisplayName("repartos por revisar · sin sesion 401; una persona o un auditor 403; nadie llega a leer")
    void soloTesoreria() throws Exception {
        mvc.perform(get("/contabilidad/repartos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/contabilidad/repartos").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/contabilidad/repartos").with(Sesiones.como("AUDITOR", "AUDITORIA_LEER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repartos);
    }

    @Test
    @DisplayName("grupos por revisar · Tesoreria ve que grupo espera un asiento y cual quedo con plata sin dueño")
    void cierres() throws Exception {
        var fecha = OffsetDateTime.parse("2026-12-25T12:00:00Z");
        when(repartos.cierresPorRevisar(any(), eq(20), any(), any()))
                .thenReturn(new ConsultarRepartos.PaginaDeCierres(
                        List.of(
                                new CierrePorRevisar(
                                        REPARTO,
                                        PERSONA,
                                        CierrePorRevisar.Motivo.FALTA_EL_ASIENTO_DE_UNA_ENTREGA,
                                        Dinero.de("0.00", Moneda.BOB),
                                        fecha),
                                new CierrePorRevisar(
                                        PERSONA,
                                        REPARTO,
                                        CierrePorRevisar.Motivo.QUEDA_PLATA_SIN_DUENO,
                                        Dinero.de("25.50", Moneda.BOB),
                                        fecha)),
                        Optional.empty()));
        mvc.perform(get("/contabilidad/cierres-de-grupos").with(Sesiones.como("TESORERIA", "TESORERIA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].motivo").value("FALTA_EL_ASIENTO_DE_UNA_ENTREGA"))
                .andExpect(jsonPath("$.items[1].motivo").value("QUEDA_PLATA_SIN_DUENO"))
                .andExpect(jsonPath("$.items[1].queda.monto").value("25.50"))
                .andExpect(jsonPath("$.items[1].queda.moneda").value("BOB"));
    }

    @Test
    @DisplayName("grupos por revisar · sin sesion 401; una persona o un auditor 403; nadie llega a leer")
    void cierresSoloTesoreria() throws Exception {
        mvc.perform(get("/contabilidad/cierres-de-grupos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/contabilidad/cierres-de-grupos").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/contabilidad/cierres-de-grupos").with(Sesiones.como("AUDITOR", "AUDITORIA_LEER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repartos);
    }
}
