package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * EJEC10 · {@code GET /entregas/{id}} y {@code GET /entregas}: matriz de autorizacion negativa (sin token, rol sin
 * permiso, permiso de otro modulo), los tres permisos que SI leen, el 404 del contrato y la respuesta minima (sin
 * cuenta destino ni datos personales).
 */
@PruebaWeb(EntregasController.class)
class LecturaDeEntregasWebTest {

    private static final UUID ENTREGA = UUID.fromString("cccccccc-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCobro consultarMiCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RetomarEntregaFallida retomas;

    @MockitoBean
    private ConsultarEntregas consultas;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    private static ConsultarEntregas.Vista vista() {
        UUID x = UUID.fromString("cccccccc-0000-4000-8000-000000000009");
        var d = new bo.aportaya.entregas.dominio.LecturaDeEntrega.Detalle(
                ENTREGA,
                "AUTORIZADA",
                x,
                x,
                x,
                x,
                x,
                LocalDate.of(2026, 12, 5),
                "TRANSFERENCIA_BANCARIA",
                new BigDecimal("6000.00"),
                new BigDecimal("150.00"),
                new BigDecimal("5850.00"),
                "BOB",
                x,
                OffsetDateTime.parse("2026-12-02T10:00:00Z"),
                null,
                "FONDEADO",
                new BigDecimal("6000.00"),
                new BigDecimal("6000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                x,
                OffsetDateTime.parse("2026-12-02T09:00:00Z"),
                null,
                null,
                null,
                null,
                UUID.randomUUID());
        var linea = new bo.aportaya.entregas.dominio.LecturaDeEntrega.Deduccion(
                "COSTO_TRANSFERENCIA", "Costo de la transferencia", new BigDecimal("150.00"), true, null);
        return new ConsultarEntregas.Vista(d, List.of(linea), false, true);
    }

    @Test
    @DisplayName("sin token: 401 y no llega al caso de uso")
    void sinToken() throws Exception {
        mvc.perform(get("/entregas/{id}", ENTREGA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/entregas")).andExpect(status().isUnauthorized());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("participante o permiso de otro modulo (BILLETERA_OPERAR): 403")
    void rolInsuficiente() throws Exception {
        mvc.perform(get("/entregas/{id}", ENTREGA).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/entregas").with(Sesiones.como("BACKOFFICE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("ENTREGA_EJECUTAR lee: 200 con deducciones linea por linea, neto, moneda y quien fondeo; sin cuenta")
    void tesoreriaLee() throws Exception {
        when(consultas.ver(eq(ENTREGA), eq(false), eq(true), any(), any())).thenReturn(vista());

        mvc.perform(get("/entregas/{id}", ENTREGA).with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bruto.monto").value("6000.00"))
                .andExpect(jsonPath("$.deducciones[0].monto.monto").value("150.00"))
                .andExpect(jsonPath("$.neto.monto").value("5850.00"))
                .andExpect(jsonPath("$.moneda").value("BOB"))
                .andExpect(jsonPath("$.fondeo.fondeadaPor").exists())
                .andExpect(jsonPath("$.puedoEmitir").value(true))
                .andExpect(jsonPath("$.cuentaDestinoId").doesNotExist())
                .andExpect(jsonPath("$.ordenViva").doesNotExist());
    }

    @Test
    @DisplayName(
            "ENTREGA_AUTORIZAR y AUDITORIA_LEER tambien leen; el permiso viaja al calculo de puedoAutorizar/Emitir")
    void otrosPermisosLeen() throws Exception {
        when(consultas.ver(eq(ENTREGA), anyBoolean(), anyBoolean(), any(), any()))
                .thenReturn(vista());
        mvc.perform(get("/entregas/{id}", ENTREGA).with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR")))
                .andExpect(status().isOk());
        verify(consultas).ver(eq(ENTREGA), eq(true), eq(false), any(), any());
        mvc.perform(get("/entregas/{id}", ENTREGA).with(Sesiones.como("BACKOFFICE", "AUDITORIA_LEER")))
                .andExpect(status().isOk());
        verify(consultas).ver(eq(ENTREGA), eq(false), eq(false), any(), any());
    }

    @Test
    @DisplayName("una entrega que no existe: 404 AP-CU22-16 con el esquema Error")
    void noExiste() throws Exception {
        when(consultas.ver(eq(ENTREGA), anyBoolean(), anyBoolean(), any(), any()))
                .thenThrow(new ConsultarEntregas.EntregaNoEncontrada(ENTREGA));
        mvc.perform(get("/entregas/{id}", ENTREGA).with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-16"))
                .andExpect(jsonPath("$.trazaId").exists());
    }

    @Test
    @DisplayName("la bandeja pasa bandeja, cursor y limite; un filtro invalido es 422 AP-CU22-15; limite 0 es 400")
    void bandeja() throws Exception {
        when(consultas.listar(eq(Optional.of("POR_EMITIR")), any(), any(), any(), eq(10), any(), any()))
                .thenReturn(new ConsultarEntregas.Pagina(List.of(), Optional.empty(), Optional.empty(), 2));
        mvc.perform(get("/entregas?bandeja=POR_EMITIR&limite=10").with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.omitidasSinTitular").value(2));

        when(consultas.listar(eq(Optional.of("TODAS")), any(), any(), any(), anyInt(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(22, 15), "Filtro invalido."));
        mvc.perform(get("/entregas?bandeja=TODAS").with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-15"));

        mvc.perform(get("/entregas?limite=0").with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("R10-06 · sin titular confirmado no se muestra: 503 AP-CU22-20 con el esquema Error")
    void sinTitular() throws Exception {
        when(consultas.ver(eq(ENTREGA), anyBoolean(), anyBoolean(), any(), any()))
                .thenThrow(new ConsultarEntregas.TitularNoConfirmado());
        mvc.perform(get("/entregas/{id}", ENTREGA).with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-20"));
    }
}
