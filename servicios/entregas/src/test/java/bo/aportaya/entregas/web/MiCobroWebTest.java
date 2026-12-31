package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.Deduccion;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiCuenta;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiEntrega;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** B-34 · {@code GET /entregas/mi-cobro}: matriz negativa, los errores del contrato y la forma minima del 200. */
@PruebaWeb(EntregasController.class)
class MiCobroWebTest {

    private static final UUID GRUPO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarMiCobro miCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RetomarEntregaFallida retomas;

    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    @MockitoBean
    private ConsultarEntregas consultas;

    @Test
    @DisplayName("B-34 · sin token 401; un operador sin BILLETERA_OPERAR 403; sin grupoId 400; nada se consulta")
    void negativos() throws Exception {
        mvc.perform(get("/entregas/mi-cobro").param("grupoId", GRUPO.toString()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/entregas/mi-cobro")
                        .param("grupoId", GRUPO.toString())
                        .with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/entregas/mi-cobro").with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(miCobro);
    }

    @Test
    @DisplayName("B-34 · no integra el grupo: 403 AP-CU22-19; grupos no responde: 503 AP-CU22-18")
    void erroresDelContrato() throws Exception {
        when(miCobro.ver(eq(GRUPO), anyString(), any())).thenThrow(new ConsultarMiCobro.NoEsIntegrante());
        mvc.perform(get("/entregas/mi-cobro")
                        .param("grupoId", GRUPO.toString())
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-19"));
        when(miCobro.ver(eq(GRUPO), anyString(), any())).thenThrow(new ConsultarMiCobro.PertenenciaNoConfirmada());
        mvc.perform(get("/entregas/mi-cobro")
                        .param("grupoId", GRUPO.toString())
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-18"));
    }

    @Test
    @DisplayName(
            "B-34 · 200 minimo: estado, bruto, deducciones por linea, neto, moneda, fecha y la cuenta SOLO enmascarada")
    void formaMinima() throws Exception {
        UUID entrega = UUID.randomUUID();
        var cobro = new ConsultarMiCobro.MiCobro(
                GRUPO,
                Optional.of(new MiCuenta(UUID.randomUUID(), "****8899", "Banco", "VERIFICADA", "BOB", null)),
                Optional.of(new MiEntrega(
                        entrega,
                        "PROGRAMADA",
                        UUID.randomUUID(),
                        LocalDate.of(2026, 12, 20),
                        null,
                        new BigDecimal("6000.00"),
                        new BigDecimal("150.00"),
                        new BigDecimal("5850.00"),
                        "BOB",
                        null)),
                List.of(new Deduccion(
                        "DEUDA_VENCIDA_PROPIA", "Cuota vencida propia", new BigDecimal("150.00"), true, null)),
                Optional.empty());
        when(miCobro.ver(eq(GRUPO), anyString(), any())).thenReturn(cobro);

        mvc.perform(get("/entregas/mi-cobro")
                        .param("grupoId", GRUPO.toString())
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entrega.entregaId").value(entrega.toString()))
                .andExpect(jsonPath("$.entrega.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.entrega.bruto.monto").value("6000.00"))
                .andExpect(jsonPath("$.entrega.totalDeducciones.monto").value("150.00"))
                .andExpect(jsonPath("$.entrega.neto.monto").value("5850.00"))
                .andExpect(jsonPath("$.entrega.moneda").value("BOB"))
                .andExpect(jsonPath("$.entrega.fechaProgramada").value("2026-12-20"))
                .andExpect(jsonPath("$.entrega.deducciones[0].monto.monto").value("150.00"))
                .andExpect(jsonPath("$.cuentaDestino.numeroEnmascarado").value("****8899"))
                .andExpect(jsonPath("$.cuentaDestino.titular").doesNotExist())
                .andExpect(jsonPath("$.cuentaDestino.numero").doesNotExist())
                .andExpect(jsonPath("$.enProceso").value(false));
    }

    @Test
    @DisplayName("B-34 · el aviso de envio rechazado solo sale con la entrega AUTORIZADA y sobre la cuenta rechazada")
    void envioRechazadoSoloSiSigueAutorizada() throws Exception {
        UUID cuentaId = UUID.randomUUID();
        for (String estado : List.of(
                "AUTORIZADA",
                "ANULADA",
                "REVERSADA",
                "RECHAZADA_POR_BENEFICIARIO",
                "BLOQUEADA_POR_FONDO_INCOMPLETO",
                "BLOQUEADA_POR_VALIDACION")) {
            var entrega = new MiEntrega(
                    UUID.randomUUID(),
                    estado,
                    UUID.randomUUID(),
                    LocalDate.of(2026, 12, 20),
                    null,
                    new BigDecimal("6000.00"),
                    new BigDecimal("0.00"),
                    new BigDecimal("6000.00"),
                    "BOB",
                    cuentaId);
            var cuenta = new MiCuenta(cuentaId, "****8899", "Banco", "VERIFICADA", "BOB", null);
            when(miCobro.ver(eq(GRUPO), anyString(), any()))
                    .thenReturn(new ConsultarMiCobro.MiCobro(
                            GRUPO, Optional.of(cuenta), Optional.of(entrega), List.of(), Optional.empty()));

            mvc.perform(get("/entregas/mi-cobro")
                            .param("grupoId", GRUPO.toString())
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.entrega.estado").value(estado))
                    .andExpect(jsonPath("$.entrega.envioRechazado").value("AUTORIZADA".equals(estado)));
        }
    }

    @Test
    @DisplayName("6.3.0 · en proceso sin entrega: dice el turno y nada del motivo")
    void enProceso() throws Exception {
        UUID turno = UUID.randomUUID();
        when(miCobro.ver(eq(GRUPO), anyString(), any()))
                .thenReturn(new ConsultarMiCobro.MiCobro(
                        GRUPO, Optional.empty(), Optional.empty(), List.of(), Optional.of(turno)));

        mvc.perform(get("/entregas/mi-cobro")
                        .param("grupoId", GRUPO.toString())
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enProceso").value(true))
                .andExpect(jsonPath("$.turnoId").value(turno.toString()))
                .andExpect(jsonPath("$.motivo").doesNotExist())
                .andExpect(jsonPath("$.espera").doesNotExist());
    }
}
