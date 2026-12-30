package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaCierreBilletera;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaTransferencia;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Tableros · H8.S3.M4 — retener, cerrar una retención, transferir, cerrar la billetera y listar movimientos: el
 * desenlace de la retención lo dice el llamador, y lo que el contrato no declara es 400 sin llegar al caso de uso.
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class BilleteraMovimientosWebTest extends BaseDeOperacionesWeb {

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.RetencionConfirmada retenciones;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDeInversion liberacionDeInversion;

    @Test
    @DisplayName("retención · 201 con disponible y retenido; la clave llega al caso de uso")
    void retener() throws Exception {
        when(retenciones.retener(any(), eq(CLAVE), any(), any()))
                .thenReturn(new CU13RetenerSaldo.SalidaRetencion(RETENCION, bob("400.00"), bob("100.00"), null));

        mvc.perform(operar(
                        post("/billetera/retenciones"),
                        """
                        {"cuentaBilleteraId":"%s","monto":{"monto":"100.00","moneda":"BOB"},"motivo":"APORTE"}"""
                                .formatted(CUENTA),
                        "BILLETERA_OPERAR"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.saldoRetenido.monto").value("100.00"));
    }

    @Test
    @DisplayName("cierre de retención · 403 a la persona aunque opere su billetera; inversiones solo la libera")
    void cerrarRetencion() throws Exception {
        when(liberacionDeInversion.liberar(eq(RETENCION), any()))
                .thenReturn(new CU13RetenerSaldo.SalidaCierre(RETENCION, "LIBERADA", bob("500.00"), bob("0.00")));
        var ruta = "/billetera/retenciones/{id}/cierre";
        mvc.perform(operar(post(ruta, RETENCION), "{\"desenlace\":\"LIBERADA\"}", "BILLETERA_OPERAR"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(liberacionDeInversion);
        mvc.perform(operar(post(ruta, RETENCION), "{\"desenlace\":\"LIBERADA\"}", "SERVICIO_INVERSIONES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("LIBERADA"));
        mvc.perform(operar(post(ruta, RETENCION), "{\"desenlace\":\"EJECUTADA\"}", "SERVICIO_INVERSIONES"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU13-05"));
        verify(liberacionDeInversion).liberar(eq(RETENCION), any());
    }

    @Test
    @DisplayName(
            "cierre de retención · 401 sin sesión; 403 a la persona, a otro servicio y al backoffice; no se cierra nada")
    void cerrarRetencionSinPermiso() throws Exception {
        String libera = "{\"desenlace\":\"LIBERADA\"}";
        mvc.perform(post("/billetera/retenciones/{id}/cierre", RETENCION)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(libera))
                .andExpect(status().isUnauthorized());
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR", "BILLETERA_VER"),
                Sesiones.como("SERVICIO_PUBLICIDAD"),
                Sesiones.como("BACKOFFICE", "TESORERIA"),
                Sesiones.sinPermisos())) {
            mvc.perform(post("/billetera/retenciones/{id}/cierre", RETENCION)
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(libera)
                            .with(sesion))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(liberacionDeInversion);
    }

    @Test
    @DisplayName("cierre de retención · 400 con un desenlace que el contrato no declara")
    void cerrarRetencionInvalida() throws Exception {
        mvc.perform(operar(
                        post("/billetera/retenciones/{id}/cierre", RETENCION),
                        "{\"desenlace\":\"BORRADA\"}",
                        "SERVICIO_INVERSIONES"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(liberacionDeInversion);
    }

    @Test
    @DisplayName(
            "F1.L1.M01 · transferencia y retencion con importe negativo: 400 AP-VAL-01 con el campo, sin caso de uso")
    void importesNegativos() throws Exception {
        String transferencia =
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"ana.qr"},
                 "monto":{"monto":"-50.00","moneda":"BOB"},"concepto":"Cuota"}"""
                        .formatted(CUENTA);
        mvc.perform(operar(post("/billetera/transferencias"), transferencia, "BILLETERA_OPERAR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle['monto.monto']").exists());
        String retencion =
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"-0.01","moneda":"BOB"},"motivo":"APORTE"}"""
                        .formatted(CUENTA);
        mvc.perform(operar(post("/billetera/retenciones"), retencion, "BILLETERA_OPERAR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle['monto.monto']").exists());
        verifyNoInteractions(movimientos, cu13, retenciones);
    }

    @Test
    @DisplayName("transferencia · 200 con lo que responde el caso de uso; 403 con solo BILLETERA_VER")
    void transferir() throws Exception {
        var salida = new SalidaTransferencia();
        salida.setTransaccionId(UUID.randomUUID());
        salida.setObligacionSaldada(false);
        when(movimientos.transferir(any(), any(), any())).thenReturn(ResponseEntity.ok(salida));
        String cuerpo =
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"ana.qr"},
                 "monto":{"monto":"50.00","moneda":"BOB"},"concepto":"Cuota"}"""
                        .formatted(CUENTA);

        mvc.perform(operar(post("/billetera/transferencias"), cuerpo, "BILLETERA_OPERAR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.obligacionSaldada").value(false));
        mvc.perform(operar(post("/billetera/transferencias"), cuerpo, "BILLETERA_VER"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("cierre de billetera · 201 y 400 con un destino del saldo que el contrato no declara")
    void cerrarBilletera() throws Exception {
        var salida = new SalidaCierreBilletera();
        salida.setSolicitudId(UUID.randomUUID());
        when(movimientos.cerrar(any(), any()))
                .thenReturn(ResponseEntity.status(HttpStatus.CREATED).body(salida));

        mvc.perform(operar(
                        post("/billetera/cierres"),
                        """
                        {"cuentaBilleteraId":"%s","motivo":"Ya no la uso","destinoSaldo":"RETIRO"}"""
                                .formatted(CUENTA),
                        "BILLETERA_OPERAR"))
                .andExpect(status().isCreated());
        mvc.perform(operar(
                        post("/billetera/cierres"),
                        """
                        {"cuentaBilleteraId":"%s","motivo":"Ya no la uso","destinoSaldo":"REGALO"}"""
                                .formatted(CUENTA),
                        "BILLETERA_OPERAR"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("movimientos · 200 con cada línea; 400 con un límite fuera de 1..100")
    void movimientos() throws Exception {
        when(consultasDeMovimientos.ejecutar(
                        eq(CUENTA), eq(5), any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any()))
                .thenReturn(new ConsultarMovimientosBilletera.Salida(
                        CUENTA,
                        List.of(new ConsultarMovimientosBilletera.Movimiento(
                                UUID.randomUUID(),
                                "CREDITO",
                                bob("500.00"),
                                bob("500.00"),
                                bob("0.00"),
                                "Recarga",
                                "Depósito a tu cuenta",
                                OffsetDateTime.of(2026, 10, 17, 12, 0, 0, 0, ZoneOffset.UTC))),
                        java.util.Optional.empty()));

        mvc.perform(get("/billetera/{id}/movimientos", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movimientos[0].monto.monto").value("500.00"))
                .andExpect(jsonPath("$.movimientos[0].descripcion").value("Depósito a tu cuenta"));
        // 3.56.0: el periodo y el cursor llegan al caso de uso tal cual.
        UUID cursor = UUID.randomUUID();
        mvc.perform(get("/billetera/{id}/movimientos", CUENTA)
                        .param("desde", "2026-10-01")
                        .param("hasta", "2026-10-31")
                        .param("antesDe", cursor.toString())
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(consultasDeMovimientos)
                .ejecutar(
                        eq(CUENTA),
                        eq(5),
                        eq(new ConsultarMovimientosBilletera.Periodo(
                                java.time.LocalDate.of(2026, 10, 1), java.time.LocalDate.of(2026, 10, 31), cursor)),
                        any(),
                        org.mockito.ArgumentMatchers.anyBoolean(),
                        any());
        mvc.perform(get("/billetera/{id}/movimientos", CUENTA)
                        .param("limite", "101")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("reclamar un cobro · sin sesion 401; sin BILLETERA_VER 403")
    void reclamarUnCobro() throws Exception {
        String cuerpo = "{\"motivo\":\"No reconozco ese cobro, esa plata era mia\"}";
        mvc.perform(post("/billetera/restituciones/{reversoId}/reclamo", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/billetera/restituciones/{reversoId}/reclamo", UUID.randomUUID())
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
    }
}
