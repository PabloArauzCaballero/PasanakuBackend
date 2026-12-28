package bo.aportaya.nucleofinanciero.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC10 · {@code GET /billetera/retiros/{ordenId}}: matriz de autorizacion negativa (sin token, participante,
 * permiso de otro modulo), el permiso que lee (AUDITORIA_LEER), el 404 del contrato y la respuesta minima (destino enmascarado,
 * sin documento ni numero completo).
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class RetiroPorIdWebTest extends BaseDeOperacionesWeb {

    private static final UUID ORDEN_LEIDA = UUID.fromString("dddddddd-0000-4000-8000-000000000001");

    private static bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.Vista retiroLeido(boolean vigente) {
        UUID x = UUID.fromString("dddddddd-0000-4000-8000-000000000009");
        var o = new bo.aportaya.nucleofinanciero.dominio.LecturaDeRetiro(
                ORDEN_LEIDA,
                "AUTORIZADA",
                x,
                x,
                new java.math.BigDecimal("6000.00"),
                new java.math.BigDecimal("5.00"),
                new java.math.BigDecimal("5995.00"),
                "BOB",
                true,
                java.time.OffsetDateTime.parse("2026-12-02T10:00:00Z"),
                null,
                x,
                null,
                "CUENTA_BANCARIA",
                "BNB",
                "****1234",
                "Titular Sintetico",
                true,
                "BOB",
                java.time.OffsetDateTime.parse("2026-12-01T10:00:00Z"),
                java.time.OffsetDateTime.parse("2026-12-03T10:00:00Z"),
                "MONTO_ALTO");
        return new bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.Vista(o, vigente);
    }

    @Test
    @DisplayName(
            "EJEC10 · retiro por id sin token: 401; participante, BILLETERA_OPERAR o TESORERIA: 403; nada llega a la consulta")
    void retiroPorIdNegativos() throws Exception {
        mvc.perform(get("/billetera/retiros/{id}", ORDEN_LEIDA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/billetera/retiros/{id}", ORDEN_LEIDA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billetera/retiros/{id}", ORDEN_LEIDA).with(Sesiones.como("TESORERIA", "ENTREGA_EJECUTAR")))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(consultarRetiroPorId);
    }

    @Test
    @DisplayName(
            "EJEC10 · AUDITORIA_LEER lee el retiro: destino enmascarado, titular, ultimo cambio y enfriamiento VIGENTE;"
                    + " sin documento ni numero completo, y sin nada de aprobacion (F2.L4.M01)")
    void retiroPorIdAuditoria() throws Exception {
        org.mockito.Mockito.when(consultarRetiroPorId.ver(
                        org.mockito.ArgumentMatchers.eq(ORDEN_LEIDA),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(retiroLeido(true));

        mvc.perform(get("/billetera/retiros/{id}", ORDEN_LEIDA).with(Sesiones.como("AUDITOR", "AUDITORIA_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("AUTORIZADA"))
                .andExpect(jsonPath("$.neto.monto").value("5995.00"))
                .andExpect(jsonPath("$.motivoRetencion").value("MONTO_ALTO"))
                .andExpect(jsonPath("$.destino.enmascarado").value("****1234"))
                .andExpect(jsonPath("$.destino.titularNombre").value("Titular Sintetico"))
                .andExpect(jsonPath("$.destino.ultimoCambioEn").exists())
                .andExpect(jsonPath("$.destino.enfriamiento").value("VIGENTE"))
                .andExpect(jsonPath("$.destino.titularDocumento").doesNotExist())
                .andExpect(jsonPath("$.destino.numero").doesNotExist())
                .andExpect(jsonPath("$.puedeDecidir").doesNotExist())
                .andExpect(jsonPath("$.requiereDobleAprobacion").doesNotExist())
                .andExpect(jsonPath("$.aprobadaPor").doesNotExist());
    }

    @Test
    @DisplayName("EJEC10 · enfriamiento CUMPLIDO cuando la ventana de la cuenta de destino ya paso")
    void retiroPorIdEnfriamientoCumplido() throws Exception {
        org.mockito.Mockito.when(consultarRetiroPorId.ver(
                        org.mockito.ArgumentMatchers.eq(ORDEN_LEIDA),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(retiroLeido(false));
        mvc.perform(get("/billetera/retiros/{id}", ORDEN_LEIDA).with(Sesiones.como("AUDITOR", "AUDITORIA_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.destino.enfriamiento").value("CUMPLIDO"));
    }

    @Test
    @DisplayName("EJEC10 · retiro inexistente: 404 AP-CU11-16 con el esquema Error")
    void retiroPorIdNoExiste() throws Exception {
        org.mockito.Mockito.when(consultarRetiroPorId.ver(
                        org.mockito.ArgumentMatchers.eq(ORDEN_LEIDA),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenThrow(new bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.RetiroNoEncontrado(ORDEN_LEIDA));
        mvc.perform(get("/billetera/retiros/{id}", ORDEN_LEIDA).with(Sesiones.como("AUDITOR", "AUDITORIA_LEER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU11-16"));
    }

    @Test
    @DisplayName(
            "F2.L4.M01 · INVALIDO · no existe ruta de bandeja ni de aprobacion de retiros, ni para un operador con todo")
    void noHayRutaDeAprobacion() throws Exception {
        var sesion = Sesiones.como("TESORERIA", "TESORERIA", "AUDITORIA_LEER", "BILLETERA_OPERAR");
        mvc.perform(get("/billetera/retiros").with(sesion)).andExpect(status().is4xxClientError());
        mvc.perform(post("/billetera/retiros/{id}/aprobacion", ORDEN_LEIDA)
                        .with(sesion)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType("application/json")
                        .content("{\"desenlace\":\"AUTORIZADA\"}"))
                .andExpect(status().is4xxClientError());
        org.mockito.Mockito.verifyNoInteractions(consultarRetiroPorId);
    }
}
