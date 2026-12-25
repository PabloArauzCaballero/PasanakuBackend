package bo.aportaya.inversiones.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.inversiones.aplicacion.CU122ResolverSinRespuesta.Lista;
import bo.aportaya.inversiones.aplicacion.CU122ResolverSinRespuesta.Pedido;
import bo.aportaya.inversiones.aplicacion.VistaDeCierre;
import bo.aportaya.inversiones.aplicacion.VistaSinRespuesta;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** El contrato HTTP de las ordenes sin respuesta: solo Tesoreria, y lo invalido no llega al caso de uso. */
@PruebaWeb(InversionesController.class)
@Import({OperacionesDeLaInversion.class, AnalisisDeLaInversion.class})
class InversionesSinRespuestaWebTest extends BaseWebInversiones {

    private static final UUID CIERRE = UUID.fromString("f0000000-0000-4000-8000-000000000007");
    private static final OffsetDateTime CUANDO = OffsetDateTime.parse("2026-10-12T12:00:00Z");
    private static final String MOTIVO = "El aliado respondio por nota escrita";
    private static final String CONFIRMADA =
            """
            {"desenlace":"CONFIRMADA","comprobante":"NOTA-77","motivo":"%s","confirmacion":{"transaccion":"TX-1",
             "posicionExterna":"POS-1","monto":{"monto":"1000.00","moneda":"BOB"},"constitucion":"2026-10-12","vencimiento":"2027-04-10"}}
            """
                    .formatted(MOTIVO);

    private static VistaDeCierre cierre(String estado) {
        return new VistaDeCierre(
                CIERRE,
                ORDEN,
                "NO_INVERTIDA",
                "NOTA-77",
                MOTIVO,
                estado,
                CUENTA,
                CUANDO,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private ResultActions pedir(String cuerpo, String rol, String... permisos) throws Exception {
        return mvc.perform(post("/inversiones/ordenes/{id}/cierres", ORDEN)
                .with(Sesiones.como(rol, permisos))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName("CU-122 · la lista sale con la antiguedad, el importe con su moneda y el cierre pedido")
    void lista() throws Exception {
        when(resolver.listar(anyInt(), any(), anyString()))
                .thenReturn(new Lista(
                        List.of(new VistaSinRespuesta(
                                ORDEN,
                                CUENTA,
                                "DPF-T",
                                "DPF",
                                new BigDecimal("1000.00"),
                                "BOB",
                                "INCIERTA",
                                CUANDO,
                                30,
                                9,
                                Optional.of(CUANDO.plusHours(1)),
                                Optional.of("SIN_RESPUESTA"),
                                true,
                                Optional.of(cierre("SOLICITADA")))),
                        3));

        mvc.perform(get("/inversiones/ordenes-sin-respuesta").with(Sesiones.como("TESORERIA", "TESORERIA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.ordenes[0].horas").value(30))
                .andExpect(jsonPath("$.ordenes[0].monto.monto").value("1000.00"))
                .andExpect(jsonPath("$.ordenes[0].monto.moneda").value("BOB"))
                .andExpect(jsonPath("$.ordenes[0].ultimoResultado").value("SIN_RESPUESTA"))
                .andExpect(jsonPath("$.ordenes[0].cierre.estado").value("SOLICITADA"));
    }

    @Test
    @DisplayName("CU-122 · pedir el cierre lleva los datos del comprobante, y responde 201")
    void pide() throws Exception {
        when(resolver.solicitar(any(), eq(CLAVE), any())).thenReturn(cierre("SOLICITADA"));

        pedir(CONFIRMADA, "TESORERIA", "TESORERIA_OPERAR")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cierreId").value(CIERRE.toString()));

        var pedido = ArgumentCaptor.forClass(Pedido.class);
        verify(resolver).solicitar(pedido.capture(), eq(CLAVE), any());
        var s = pedido.getValue().confirmacion().orElseThrow();
        assertThat(s.monto()).isEqualByComparingTo("1000.00");
        assertThat(s.posicionExterna()).isEqualTo("POS-1");
        assertThat(s.vencimiento().orElseThrow()).hasToString("2027-04-10");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"desenlace\":\"NO_INVERTIDA\",\"comprobante\":\"NOTA-77\"}",
                "{\"desenlace\":\"NO_INVERTIDA\",\"comprobante\":\"NOTA-77\",\"motivo\":\"corto\"}",
                "{\"desenlace\":\"NO_INVERTIDA\",\"motivo\":\"El aliado respondio por nota escrita\"}",
                "{\"desenlace\":\"OTRA\",\"comprobante\":\"NOTA-77\",\"motivo\":\"El aliado respondio por nota escrita\"}",
                "{\"desenlace\":\"NO_INVERTIDA\",\"comprobante\":\"NOTA-77\",\"motivo\":\"El aliado respondio por nota escrita\",\"autorizadaPor\":\"yo\"}"
            })
    @DisplayName("rechaza con 400 un pedido sin comprobante, sin motivo, con otro desenlace o con campos de mas")
    void invalidos(String cuerpo) throws Exception {
        pedir(cuerpo, "TESORERIA", "TESORERIA_OPERAR").andExpect(status().isBadRequest());
        verifyNoInteractions(resolver);
    }

    @Test
    @DisplayName("rechaza a quien opera su billetera, al administrador y a quien solo audita: 403 en las cuatro rutas")
    void sinPermiso() throws Exception {
        for (String permiso : List.of("BILLETERA_OPERAR", "INVERSION_OPERAR", "ADMIN_PLATAFORMA", "AUDITORIA_LEER")) {
            mvc.perform(post("/inversiones/ordenes/{id}/cierres", ORDEN)
                            .with(Sesiones.como("OTRO", permiso))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CONFIRMADA))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/inversiones/ordenes-sin-respuesta").with(Sesiones.como("OTRO", permiso)))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/inversiones/cierres/{id}/autorizacion", CIERRE).with(Sesiones.como("OTRO", permiso)))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/inversiones/cierres/{id}/descarte", CIERRE)
                            .with(Sesiones.como("OTRO", permiso))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"motivo\":\"" + MOTIVO + "\"}"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(resolver);
    }

    @Test
    @DisplayName("CU-122 · autorizar lo propio sale como 422 AP-CU122-10")
    void cuatroOjos() throws Exception {
        when(resolver.autorizar(any(), any())).thenThrow(new ErrorDeNegocio(CodigoError.de(122, 10), "la misma"));

        mvc.perform(post("/inversiones/cierres/{id}/autorizacion", CIERRE)
                        .with(Sesiones.como("TESORERIA", "TESORERIA_OPERAR")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU122-10"));
    }
}
