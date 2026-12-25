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
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMisRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.RetiroNoEncontrado;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo;
import bo.aportaya.nucleofinanciero.dominio.MiRetiro;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-11 · los retiros propios por HTTP (2.2.0): forma, paginado y que el retiro ajeno sea un 404. */
@PruebaWeb(BilleteraController.class)
@MockitoBean(
        types = {
            FondeoDeLaBilletera.class,
            MovimientosDeLaBilletera.class,
            QrDeLaBilletera.class,
            ConsultarRetiro.class,
            ConsultarRecarga.class,
            BandejaDeRecargas.class,
            ConsultarSaldo.class,
            ConsultarMovimientosBilletera.class,
            CU11RetirarSaldo.class,
            CU13RetenerSaldo.class,
            CU13LiberarRetencionDelMercado.class,
            CU14ReversarTransaccion.class,
            CU15EmitirExtracto.class,
            bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso.class,
            CU17BloquearPorAutoridad.class
        })
class MisRetirosWebTest {

    private static final UUID CUENTA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000001");
    private static final UUID ORDEN = UUID.fromString("eeeeeeee-0000-4000-8000-000000000011");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarMisRetiros retiros;

    private static MiRetiro enCamino() {
        return new MiRetiro(
                ORDEN,
                "EN_PROCESO",
                Dinero.de("100.00", Moneda.BOB),
                Dinero.de("2.00", Moneda.BOB),
                Dinero.de("98.00", Moneda.BOB),
                OffsetDateTime.parse("2026-12-25T12:00:00Z"),
                Optional.empty(),
                "Banco Sintetico",
                "****4321");
    }

    @Test
    @DisplayName("mis retiros · 200 con la pagina, su cursor y sin fecha de fin mientras esta en camino")
    void listar() throws Exception {
        when(retiros.listar(eq(CUENTA), eq(1), any(), any()))
                .thenReturn(new ConsultarMisRetiros.Pagina(List.of(enCamino()), Optional.of("sigue")));

        mvc.perform(get("/billetera/{c}/retiros", CUENTA)
                        .param("limite", "1")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].estado").value("EN_PROCESO"))
                .andExpect(jsonPath("$.items[0].costoRetiro.monto").value("2.00"))
                .andExpect(jsonPath("$.items[0].destino.enmascarado").value("****4321"))
                .andExpect(jsonPath("$.items[0].resueltoEn").doesNotExist())
                .andExpect(jsonPath("$.proximoCursor").value("sigue"));
    }

    @Test
    @DisplayName("mis retiros · los de una billetera ajena: 404 en la lista y en el detalle")
    void ajenos() throws Exception {
        when(retiros.listar(eq(CUENTA), anyInt(), any(), any())).thenThrow(new RetiroNoEncontrado(CUENTA));
        when(retiros.ver(eq(CUENTA), eq(ORDEN), any())).thenThrow(new RetiroNoEncontrado(ORDEN));

        mvc.perform(get("/billetera/{c}/retiros", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/billetera/{c}/retiros/{o}", CUENTA, ORDEN)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("mis retiros · sin sesion 401, sin permiso 403 y limite fuera de rango 400: no llega al caso de uso")
    void bordes() throws Exception {
        mvc.perform(get("/billetera/{c}/retiros", CUENTA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/billetera/{c}/retiros/{o}", CUENTA, ORDEN)
                        .with(Sesiones.como("PARTICIPANTE", "OTRO_PERMISO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billetera/{c}/retiros", CUENTA)
                        .param("limite", "0")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(retiros);
    }
}
