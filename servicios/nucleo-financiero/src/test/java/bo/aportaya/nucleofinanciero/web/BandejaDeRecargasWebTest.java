package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas;
import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas.Fila;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H4.S2.M1 · la bandeja y la ficha de recargas por HTTP: matriz de autorizacion negativa, 200 y rechazos del contrato. */
@PruebaWeb(
        value = BilleteraController.class,
        properties = {"aportaya.retiro.doble-aprobacion-desde=5000.00"})
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class BandejaDeRecargasWebTest extends BaseDeOperacionesWeb {

    private static final UUID ORDEN = UUID.fromString("dddddddd-0000-4000-8000-0000000000b1");
    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 8, 12, 0, 0, 0, ZoneOffset.UTC);

    private static Fila fila() {
        return new Fila(
                ORDEN,
                UUID.fromString("dddddddd-0000-4000-8000-0000000000b2"),
                "PENDIENTE",
                "QR",
                Dinero.de("500.00", Moneda.BOB),
                Dinero.de("495.00", Moneda.BOB),
                AHORA,
                AHORA.plusMinutes(30),
                Optional.empty());
    }

    @Test
    @DisplayName("sin token: 401; participante, BILLETERA_VER y otros permisos: 403; nada llega al caso de uso")
    void negativos() throws Exception {
        for (String ruta : List.of("/billetera/recargas", "/billetera/recargas/" + ORDEN + "/operacion")) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
            mvc.perform(get(ruta).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isForbidden());
            mvc.perform(get(ruta).with(Sesiones.como("TESORERIA", "RETIRO_APROBAR")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(bandejaDeRecargasMock);
    }

    @Test
    @DisplayName("RECARGA_VER lista: filas con moneda, sin datos de la persona, y el cursor de la siguiente pagina")
    void lista() throws Exception {
        when(bandejaDeRecargasMock.listar(any(), any(), any(), anyInt(), any(), any()))
                .thenReturn(new BandejaDeRecargas.Pagina(List.of(fila()), Optional.of(AHORA), Optional.of(ORDEN)));

        mvc.perform(get("/billetera/recargas?estado=PENDIENTE&limite=1")
                        .with(Sesiones.como("TESORERIA", "RECARGA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].ordenRecargaId").value(ORDEN.toString()))
                .andExpect(jsonPath("$.items[0].bruto.moneda").value("BOB"))
                .andExpect(jsonPath("$.items[0].acreditara.monto").value("495.00"))
                .andExpect(jsonPath("$.items[0].titular").doesNotExist())
                .andExpect(jsonPath("$.proximoId").value(ORDEN.toString()));
    }

    @Test
    @DisplayName("cursor a medias: 422 AP-CU10-10 con el esquema Error")
    void cursorIncompleto() throws Exception {
        when(bandejaDeRecargasMock.listar(any(), any(), any(), anyInt(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(10, 10), "El cursor de la bandeja va completo."));

        mvc.perform(get("/billetera/recargas?despuesDeFecha=2026-12-08T12:00:00Z")
                        .with(Sesiones.como("TESORERIA", "RECARGA_VER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU10-10"));
    }

    @Test
    @DisplayName("ficha: 200 con el asiento y las discrepancias; 404 AP-CU10-09 si la orden no existe")
    void ficha() throws Exception {
        UUID asiento = UUID.fromString("dddddddd-0000-4000-8000-0000000000b3");
        when(bandejaDeRecargasMock.ficha(eq(ORDEN), any(), any()))
                .thenReturn(new BandejaDeRecargas.Vista(
                        fila(),
                        Optional.of(asiento),
                        List.of(
                                new BandejaDeRecargas.Linea(
                                        "1.1.01",
                                        bo.aportaya.plataforma.dominio.Dinero.de(
                                                "140.00", bo.aportaya.plataforma.dominio.Moneda.BOB),
                                        bo.aportaya.plataforma.dominio.Dinero.cero(
                                                bo.aportaya.plataforma.dominio.Moneda.BOB)),
                                new BandejaDeRecargas.Linea(
                                        "2.1.01",
                                        bo.aportaya.plataforma.dominio.Dinero.cero(
                                                bo.aportaya.plataforma.dominio.Moneda.BOB),
                                        bo.aportaya.plataforma.dominio.Dinero.de(
                                                "140.00", bo.aportaya.plataforma.dominio.Moneda.BOB))),
                        List.of()));

        mvc.perform(get("/billetera/recargas/{id}/operacion", ORDEN).with(Sesiones.como("TESORERIA", "RECARGA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asientoContableId").value(asiento.toString()))
                .andExpect(jsonPath("$.asiento.lineas.length()").value(2))
                .andExpect(jsonPath("$.asiento.lineas[0].debe.monto").value("140.00"))
                .andExpect(jsonPath("$.asiento.lineas[1].haber.monto").value("140.00"))
                .andExpect(jsonPath("$.discrepancias").isEmpty())
                .andExpect(jsonPath("$.orden.cobroQr").doesNotExist());

        when(bandejaDeRecargasMock.ficha(eq(ORDEN), any(), any()))
                .thenThrow(new bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga.RecargaNoEncontrada(ORDEN));
        mvc.perform(get("/billetera/recargas/{id}/operacion", ORDEN).with(Sesiones.como("TESORERIA", "RECARGA_VER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU10-09"));
    }
}
