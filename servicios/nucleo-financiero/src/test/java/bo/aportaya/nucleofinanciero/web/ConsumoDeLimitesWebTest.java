package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarConsumoDeLimites;
import bo.aportaya.plataforma.dominio.Dinero;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Prueba de CONTRATO del lado productor de {@code consultarConsumoDeLimites} (H4.S5.M2): la forma que lee
 * {@code cumplimiento} ({@code ConsumoDeLimitesPorHttp}) y la matriz negativa de autorizacion — un usuario final, otro
 * servicio y una sesion sin permisos reciben 403 y el caso de uso nunca se invoca; sin token, 401.
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class,
            bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga.class,
            bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas.class
        })
// Las dependencias de BilleteraController, las mismas que declara InversionesWebTest.
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto.class,
            bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.class,
            MovimientosDeLaBilletera.class,
            bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision.class,
            bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.class,
            bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion.class,
            bo.aportaya.nucleofinanciero.aplicacion.CuentaPropia.class,
            bo.aportaya.nucleofinanciero.aplicacion.OrdenesExistentes.class,
            QrDeLaBilletera.class
        })
class ConsumoDeLimitesWebTest {

    private static final UUID CUENTA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000041");
    private static final UUID LIMITE = UUID.fromString("eeeeeeee-0000-4000-8000-000000000042");
    private static final OffsetDateTime INICIO = OffsetDateTime.of(2026, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarConsumoDeLimites consumos;

    @Test
    @DisplayName("200: SERVICIO_CUMPLIMIENTO recibe el nivel y el acumulado como cadena con moneda")
    void servicioLee() throws Exception {
        when(consumos.ejecutar(eq(CUENTA), any()))
                .thenReturn(Optional.of(new ConsultarConsumoDeLimites.Salida(
                        CUENTA,
                        "ESTANDAR",
                        INICIO.plusDays(2),
                        List.of(new ConsultarConsumoDeLimites.Consumo(
                                LIMITE, INICIO, INICIO.plusMonths(1), Dinero.de("4200.00", Moneda.BOB), 8)))));

        mvc.perform(get("/billetera/{id}/consumo-de-limites", CUENTA).with(Sesiones.como("SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuentaId").value(CUENTA.toString()))
                .andExpect(jsonPath("$.nivelDebidaDiligencia").value("ESTANDAR"))
                .andExpect(jsonPath("$.consumos[0].limiteId").value(LIMITE.toString()))
                .andExpect(jsonPath("$.consumos[0].montoAcumulado.monto").value("4200.00"))
                .andExpect(jsonPath("$.consumos[0].montoAcumulado.moneda").value("BOB"))
                .andExpect(jsonPath("$.consumos[0].cantidadAcumulada").value(8));
    }

    @Test
    @DisplayName("200 con lista vacia: una cuenta que no consumio nada en sus ventanas vigentes")
    void sinConsumo() throws Exception {
        when(consumos.ejecutar(eq(CUENTA), any()))
                .thenReturn(
                        Optional.of(new ConsultarConsumoDeLimites.Salida(CUENTA, "SIMPLIFICADA", INICIO, List.of())));

        mvc.perform(get("/billetera/{id}/consumo-de-limites", CUENTA).with(Sesiones.como("SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consumos").isEmpty());
    }

    @Test
    @DisplayName("404: la cuenta no existe")
    void cuentaInexistente() throws Exception {
        when(consumos.ejecutar(eq(CUENTA), any())).thenReturn(Optional.empty());

        mvc.perform(get("/billetera/{id}/consumo-de-limites", CUENTA).with(Sesiones.como("SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName(
            "403: el titular con BILLETERA_VER, otro servicio y una sesion sin permisos no leen; el caso de uso no corre")
    void otrosNoLeen() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR"),
                Sesiones.como("SERVICIO_ENTREGAS"),
                Sesiones.como("CUMPLIMIENTO"),
                Sesiones.sinPermisos())) {
            mvc.perform(get("/billetera/{id}/consumo-de-limites", CUENTA).with(sesion))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(consumos);
    }

    @Test
    @DisplayName("401: sin token")
    void sinToken() throws Exception {
        mvc.perform(get("/billetera/{id}/consumo-de-limites", CUENTA)).andExpect(status().isUnauthorized());
        verifyNoInteractions(consumos);
    }

    @Test
    @DisplayName("400: un identificador que no es UUID no llega al caso de uso")
    void idInvalido() throws Exception {
        mvc.perform(get("/billetera/{id}/consumo-de-limites", "no-es-uuid")
                        .with(Sesiones.como("SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(consumos);
    }
}
