package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CU50ConciliarCustodia;
import bo.aportaya.nucleofinanciero.aplicacion.CU50ConciliarCustodia.SalidaConciliacion;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SesionDeCargo;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** CU-50 · quien concilia no mueve la plata que concilia, con los permisos que la siembra le da a cada cargo (ADR-095). */
@PruebaWeb(CustodiaController.class)
@MockitoBean(types = CU13LiberarRetencionDelMercado.class)
class QuienConciliaLaCustodiaWebTest {
    private static final UUID CONCILIACION = UUID.fromString("eeeeeeee-0000-4000-8000-000000000051");
    private static final String CLAVE = "eeeeeeee-0000-4000-8000-0000000000aa";
    private static final String CUERPO =
            """
            {"cuentaCustodiaId":"eeeeeeee-0000-4000-8000-000000000050","fecha":"2026-10-16",
             "saldoCustodia":{"monto":"1000.00","moneda":"BOB"},
             "saldoEnTransito":{"monto":"25.00","moneda":"BOB"}}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarTesoreria tesoreria;

    @MockitoBean
    private CU50ConciliarCustodia cu50;

    @Test
    @DisplayName("201: el cargo CONTABILIDAD concilia con lo que le da la siembra")
    void contabilidadConcilia() throws Exception {
        when(cu50.conciliarDesdeTesoreria(any(), any(), any(), any(), any()))
                .thenReturn(new SalidaConciliacion(
                        CONCILIACION, new BigDecimal("1.0250"), true, Dinero.de("25.00", Moneda.BOB), "CUADRADA"));

        conciliar("CONTABILIDAD").andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "403: {0} no concilia la custodia")
    @ValueSource(strings = {"TESORERIA", "FINANCE_MANAGER", "ADMIN_PLATAFORMA", "SUPER_ADMIN", "AUDITOR_INTERNO"})
    @DisplayName("quien acredita, paga o administra no declara la custodia que lo respalda")
    void otrosCargosNoConcilian(String cargo) throws Exception {
        conciliar(cargo)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        verifyNoInteractions(cu50);
    }

    private ResultActions conciliar(String cargo) throws Exception {
        return mvc.perform(post("/custodia/conciliaciones")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(CUERPO)
                .with(SesionDeCargo.de(cargo)));
    }
}
