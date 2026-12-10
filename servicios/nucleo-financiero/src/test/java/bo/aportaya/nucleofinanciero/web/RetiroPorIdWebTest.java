package bo.aportaya.nucleofinanciero.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC10 · {@code GET /billetera/retiros/{ordenId}}: matriz de autorizacion negativa (sin token, participante,
 * permiso de otro modulo), los dos permisos que leen, el 404 del contrato y la respuesta minima (destino enmascarado,
 * sin documento ni numero completo).
 */
@PruebaWeb(
        value = BilleteraController.class,
        properties = {"aportaya.retiro.doble-aprobacion-desde=5000.00"})
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class RetiroPorIdWebTest extends BaseDeOperacionesWeb {

    private static final UUID ORDEN_LEIDA = UUID.fromString("dddddddd-0000-4000-8000-000000000001");

    private static bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.Vista retiroLeido(boolean vigente) {
        UUID x = UUID.fromString("dddddddd-0000-4000-8000-000000000009");
        var o = new bo.aportaya.nucleofinanciero.dominio.LecturaDeRetiro(
                ORDEN_LEIDA,
                "EN_REVISION",
                x,
                x,
                new java.math.BigDecimal("6000.00"),
                new java.math.BigDecimal("5.00"),
                new java.math.BigDecimal("5995.00"),
                "BOB",
                true,
                true,
                java.time.OffsetDateTime.parse("2026-12-02T10:00:00Z"),
                null,
                null,
                x,
                "CUENTA_BANCARIA",
                "BNB",
                "****1234",
                "Titular Sintetico",
                true,
                "BOB",
                java.time.OffsetDateTime.parse("2026-12-01T10:00:00Z"),
                java.time.OffsetDateTime.parse("2026-12-03T10:00:00Z"),
                "MONTO_ALTO");
        return new bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.Vista(o, vigente, true);
    }

    @Test
    @DisplayName(
            "EJEC10 · retiro por id sin token: 401; participante o BILLETERA_OPERAR: 403; nada llega a la consulta")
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
            "EJEC10 · RETIRO_APROBAR lee el retiro: destino enmascarado, titular, ultimo cambio y enfriamiento VIGENTE;"
                    + " sin documento ni numero completo")
    void retiroPorIdAprobador() throws Exception {
        org.mockito.Mockito.when(consultarRetiroPorId.ver(
                        org.mockito.ArgumentMatchers.eq(ORDEN_LEIDA),
                        org.mockito.ArgumentMatchers.eq(true),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(retiroLeido(true));

        mvc.perform(get("/billetera/retiros/{id}", ORDEN_LEIDA).with(Sesiones.como("TESORERIA", "RETIRO_APROBAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.neto.monto").value("5995.00"))
                .andExpect(jsonPath("$.motivoRetencion").value("MONTO_ALTO"))
                .andExpect(jsonPath("$.destino.enmascarado").value("****1234"))
                .andExpect(jsonPath("$.destino.titularNombre").value("Titular Sintetico"))
                .andExpect(jsonPath("$.destino.ultimoCambioEn").exists())
                .andExpect(jsonPath("$.destino.enfriamiento").value("VIGENTE"))
                .andExpect(jsonPath("$.destino.titularDocumento").doesNotExist())
                .andExpect(jsonPath("$.destino.numero").doesNotExist())
                .andExpect(jsonPath("$.puedeDecidir").value(true));
    }

    @Test
    @DisplayName(
            "EJEC10 · AUDITORIA_LEER tambien lee (R10-11: el servicio recibe que NO puede aprobar); enfriamiento CUMPLIDO")
    void retiroPorIdAuditoria() throws Exception {
        org.mockito.Mockito.when(consultarRetiroPorId.ver(
                        org.mockito.ArgumentMatchers.eq(ORDEN_LEIDA),
                        org.mockito.ArgumentMatchers.eq(false),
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
                        org.mockito.ArgumentMatchers.eq(true),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any()))
                .thenThrow(new bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.RetiroNoEncontrado(ORDEN_LEIDA));
        mvc.perform(get("/billetera/retiros/{id}", ORDEN_LEIDA).with(Sesiones.como("TESORERIA", "RETIRO_APROBAR")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU11-16"));
    }
}
