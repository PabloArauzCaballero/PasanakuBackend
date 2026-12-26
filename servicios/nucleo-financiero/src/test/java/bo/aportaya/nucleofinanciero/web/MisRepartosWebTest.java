package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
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
import bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRepartos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Espera;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Tipo;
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

/** CU-215 · lo que a una persona le corresponde de los grupos que terminaron, por HTTP. */
@PruebaWeb(BilleteraController.class)
@MockitoBean(
        types = {
            FondeoDeLaBilletera.class,
            MovimientosDeLaBilletera.class,
            QrDeLaBilletera.class,
            ConsultarRetiro.class,
            InteresEnLaBilletera.class,
            ConsultarRecarga.class,
            BandejaDeRecargas.class,
            ConsultarSaldo.class,
            ConsultarMovimientosBilletera.class,
            CU11RetirarSaldo.class,
            CU13RetenerSaldo.class,
            CU13LiberarRetencionDelMercado.class,
            CU14ReversarTransaccion.class,
            CU14RechazarReverso.class,
            CU15EmitirExtracto.class,
            CU17BloquearPorAutoridad.class
        })
class MisRepartosWebTest {

    private static final UUID REPARTO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000081");
    private static final UUID PERSONA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000082");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarRepartos repartos;

    private static ConsultarRepartos.Pagina una() {
        return new ConsultarRepartos.Pagina(
                List.of(new PagoDeReparto(
                        REPARTO,
                        UUID.fromString("eeeeeeee-0000-4000-8000-000000000083"),
                        Tipo.DEVOLUCION,
                        UUID.fromString("eeeeeeee-0000-4000-8000-000000000084"),
                        PERSONA,
                        Dinero.de("100.00", Moneda.BOB),
                        "PENDIENTE",
                        Optional.of(Espera.SIN_BILLETERA),
                        OffsetDateTime.parse("2026-12-25T12:00:00Z"),
                        Optional.empty())),
                Optional.of(REPARTO));
    }

    @Test
    @DisplayName("mis repartos · 200 con importe, motivo y desde donde seguir; sin el identificador de la persona")
    void listar() throws Exception {
        when(repartos.mios(any(), eq(1), any())).thenReturn(una());
        mvc.perform(get("/billetera/repartos")
                        .param("limite", "1")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].monto.monto").value("100.00"))
                .andExpect(jsonPath("$.items[0].monto.moneda").value("BOB"))
                .andExpect(jsonPath("$.items[0].motivoDeEspera").value("SIN_BILLETERA"))
                .andExpect(jsonPath("$.items[0].usuarioId").doesNotExist())
                .andExpect(jsonPath("$.items[0].pagadoEn").doesNotExist())
                .andExpect(jsonPath("$.proximo").value(REPARTO.toString()));
    }

    @Test
    @DisplayName("mis repartos · sin sesion 401; sin permiso 403; limite fuera de rango 400")
    void negativas() throws Exception {
        mvc.perform(get("/billetera/repartos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/billetera/repartos").with(Sesiones.como("PARTICIPANTE", "GRUPO_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billetera/repartos")
                        .param("limite", "51")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repartos);
    }
}
