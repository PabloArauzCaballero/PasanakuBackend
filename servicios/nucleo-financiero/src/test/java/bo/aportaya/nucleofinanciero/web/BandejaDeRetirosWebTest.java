package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRetiros.Fila;
import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** CU-11 · la bandeja de retiros por HTTP: matriz de autorizacion negativa, 200 y rechazos del contrato. */
@PruebaWeb(value = BilleteraController.class)
@Import(FondeoDeLaBilletera.class)
@MockitoBean(types = CU13LiberarRetencionDelMercado.class)
class BandejaDeRetirosWebTest extends BaseDeOperacionesWeb {

    private static final String RUTA = "/billetera/retiros";
    private static final UUID ORDEN = UUID.fromString("dddddddd-0000-4000-8000-0000000000c1");
    private static final OffsetDateTime AYER = OffsetDateTime.parse("2026-12-24T12:00:00Z");

    @MockitoBean
    private BandejaDeRetiros bandeja;

    @Test
    @DisplayName("sin token: 401; participante, auditoria y ver recargas: 403; nada llega al caso de uso")
    void negativos() throws Exception {
        mvc.perform(get("/billetera/retiros")).andExpect(status().isUnauthorized());
        mvc.perform(get("/billetera/retiros").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billetera/retiros").with(Sesiones.como("TESORERIA", "RECARGA_VER", "AUDITORIA_LEER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(bandeja);
    }

    @Test
    @DisplayName("RETIRO_VER lista: importes con moneda, el trabado marcado, sin datos de la persona ni de su cuenta")
    void lista() throws Exception {
        var fila = new Fila(
                ORDEN,
                UUID.fromString("dddddddd-0000-4000-8000-0000000000c2"),
                "EN_PROCESO",
                Dinero.de("100.00", Moneda.BOB),
                Dinero.de("5.00", Moneda.BOB),
                Dinero.de("95.00", Moneda.BOB),
                Optional.empty(),
                AYER,
                Optional.empty(),
                true);
        when(bandeja.listar(any(), any(), any()))
                .thenReturn(new BandejaDeRetiros.Pagina(List.of(fila), 7, Optional.of(AYER), Optional.of(ORDEN)));

        mvc.perform(get(RUTA).param("limite", "1").with(Sesiones.como("TESORERIA", "RETIRO_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].ordenRetiroId").value(ORDEN.toString()))
                .andExpect(jsonPath("$.items[0].neto.monto").value("95.00"))
                .andExpect(jsonPath("$.items[0].neto.moneda").value("BOB"))
                .andExpect(jsonPath("$.items[0].trabado").value(true))
                .andExpect(jsonPath("$.items[0].titular").doesNotExist())
                .andExpect(jsonPath("$.items[0].destino").doesNotExist())
                .andExpect(jsonPath("$.trabados").value(7))
                .andExpect(jsonPath("$.proximoId").value(ORDEN.toString()));
    }

    @Test
    @DisplayName("filtro invalido: 422 AP-CU11-21 con el esquema Error")
    void filtroInvalido() throws Exception {
        when(bandeja.listar(any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(11, 21), "El cursor de la bandeja va completo."));

        mvc.perform(get(RUTA)
                        .param("despuesDeFecha", "2026-12-08T12:00:00Z")
                        .with(Sesiones.como("TESORERIA", "RETIRO_VER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU11-21"));
    }
}
