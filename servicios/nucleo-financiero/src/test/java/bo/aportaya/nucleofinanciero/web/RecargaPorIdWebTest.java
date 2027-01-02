package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.dominio.CobroRecibido;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S1.M2 · {@code GET /billetera/recargas/{ordenId}}: sin token 401, sin permiso 403, el 200 con el QR, el 404 del
 * contrato (la orden no existe o no es de quien pregunta). El chequeo de propiedad contra la base esta en
 * {@code CU10ConsultaDeRecargaTest}; aca se fija lo que solo se ve en HTTP.
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class RecargaPorIdWebTest extends BaseDeOperacionesWeb {

    private static final UUID ORDEN = UUID.fromString("dddddddd-0000-4000-8000-0000000000a1");

    private static ConsultarRecarga.Vista vista(String estado, Optional<CobroQr> qr) {
        return new ConsultarRecarga.Vista(
                ORDEN,
                estado,
                OffsetDateTime.of(2026, 12, 8, 12, 0, 0, 0, ZoneOffset.UTC),
                Dinero.de("495.00", Moneda.BOB),
                qr,
                Optional.empty());
    }

    @Test
    @DisplayName("sin token: 401; participante sin BILLETERA_VER o con otro permiso: 403; nada llega a la consulta")
    void negativos() throws Exception {
        mvc.perform(get("/billetera/recargas/{id}", ORDEN)).andExpect(status().isUnauthorized());
        mvc.perform(get("/billetera/recargas/{id}", ORDEN).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billetera/recargas/{id}", ORDEN).with(Sesiones.como("TESORERIA", "ENTREGA_EJECUTAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultarRecargaPorId);
    }

    @Test
    @DisplayName("200: estado, vencimiento, lo que se acreditara y el QR mientras esta PENDIENTE")
    void pendienteConQr() throws Exception {
        when(consultarRecargaPorId.ver(eq(ORDEN), any()))
                .thenReturn(vista("PENDIENTE", Optional.of(new CobroQr("PASANAKU-PRUEBA|NO-PAGABLE|ref=x", "PRUEBA"))));

        mvc.perform(get("/billetera/recargas/{id}", ORDEN).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenRecargaId").value(ORDEN.toString()))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.acreditara.monto").value("495.00"))
                .andExpect(jsonPath("$.cobroQr.origen").value("PRUEBA"));
    }

    @Test
    @DisplayName("200 de una orden EXPIRADA: sin cobroQr (ya no hay nada que pagar)")
    void expiradaSinQr() throws Exception {
        when(consultarRecargaPorId.ver(eq(ORDEN), any())).thenReturn(vista("EXPIRADA", Optional.empty()));

        mvc.perform(get("/billetera/recargas/{id}", ORDEN).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EXPIRADA"))
                .andExpect(jsonPath("$.cobroQr").doesNotExist());
    }

    @Test
    @DisplayName("200 con un cobro en revision: viaja cobroRecibido con su importe y no viaja el QR")
    void enRevision() throws Exception {
        var base = vista("PENDIENTE", Optional.empty());
        when(consultarRecargaPorId.ver(eq(ORDEN), any()))
                .thenReturn(new ConsultarRecarga.Vista(
                        base.ordenRecargaId(),
                        base.estado(),
                        base.expiraEn(),
                        base.acreditara(),
                        base.qr(),
                        Optional.of(
                                new CobroRecibido(CobroRecibido.Estado.EN_REVISION, Dinero.de("150.00", Moneda.BOB)))));

        mvc.perform(get("/billetera/recargas/{id}", ORDEN).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cobroRecibido.estado").value("EN_REVISION"))
                .andExpect(jsonPath("$.cobroRecibido.monto.monto").value("150.00"))
                .andExpect(jsonPath("$.cobroQr").doesNotExist());
    }

    @Test
    @DisplayName("404 AP-CU10-09 con el esquema Error cuando la orden no existe o no es de quien pregunta")
    void noExiste() throws Exception {
        when(consultarRecargaPorId.ver(eq(ORDEN), any())).thenThrow(new ConsultarRecarga.RecargaNoEncontrada(ORDEN));

        mvc.perform(get("/billetera/recargas/{id}", ORDEN).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU10-09"));
    }
}
