package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarOperacionesConfirmadas;
import bo.aportaya.nucleofinanciero.dominio.OperacionDelLibro;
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
 * Contrato del lado productor de {@code listarOperacionesConfirmadas} y {@code verOperacionConfirmada}: la forma que lee
 * {@code cumplimiento} y la matriz negativa. Una persona, un operador de cumplimiento, otro servicio y una sesion sin
 * permisos reciben 403 sin que el caso de uso corra; sin token, 401.
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera.class,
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
            bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.class,
            MovimientosDeLaBilletera.class,
            bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision.class,
            bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.class,
            bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion.class,
            bo.aportaya.nucleofinanciero.aplicacion.CuentaPropia.class,
            bo.aportaya.nucleofinanciero.aplicacion.OrdenesExistentes.class,
            QrDeLaBilletera.class
        })
class OperacionesConfirmadasWebTest {

    private static final UUID TRANSACCION = UUID.fromString("eeeeeeee-0000-4000-8000-000000000141");
    private static final UUID TITULAR = UUID.fromString("eeeeeeee-0000-4000-8000-000000000142");
    private static final OffsetDateTime CUANDO = OffsetDateTime.of(2026, 12, 1, 3, 30, 0, 0, ZoneOffset.UTC);
    private static final String LISTA = "/billetera/operaciones-confirmadas";
    private static final String UNA = "/billetera/operaciones-confirmadas/{id}";
    private static final String DE_UNA_PERSONA = "/billetera/personas/{id}/operaciones-confirmadas";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso rechazarReverso;

    @MockitoBean
    private ConsultarOperacionesConfirmadas operaciones;

    private static OperacionDelLibro operacion(Optional<UUID> titular) {
        return new OperacionDelLibro(TRANSACCION, 7L, "RECARGA", titular, Dinero.de("900.00", Moneda.USD), CUANDO);
    }

    @Test
    @DisplayName("200: la lista trae secuencia, tipo, titular e importe como cadena con moneda")
    void lista() throws Exception {
        when(operaciones.despuesDe(eq(6L), eq(200), any())).thenReturn(List.of(operacion(Optional.of(TITULAR))));

        mvc.perform(get(LISTA).param("despuesDe", "6").with(Sesiones.como("SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operaciones[0].transaccionId").value(TRANSACCION.toString()))
                .andExpect(jsonPath("$.operaciones[0].secuencia").value(7))
                .andExpect(jsonPath("$.operaciones[0].tipo").value("RECARGA"))
                .andExpect(jsonPath("$.operaciones[0].titularId").value(TITULAR.toString()))
                .andExpect(jsonPath("$.operaciones[0].monto.monto").value("900.00"))
                .andExpect(jsonPath("$.operaciones[0].monto.moneda").value("USD"));
    }

    @Test
    @DisplayName("200: las de una persona se piden desde un instante y siguen por secuencia")
    void deUnaPersona() throws Exception {
        when(operaciones.deLaPersona(eq(TITULAR), eq(CUANDO), eq(6L), eq(500), any()))
                .thenReturn(List.of(operacion(Optional.of(TITULAR))));
        mvc.perform(get(DE_UNA_PERSONA, TITULAR)
                        .param("desde", "2026-12-01T03:30:00Z")
                        .param("despuesDe", "6")
                        .param("limite", "500")
                        .with(Sesiones.como("SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operaciones[0].transaccionId").value(TRANSACCION.toString()));
    }

    @Test
    @DisplayName("200: una operacion sin persona titular no trae titularId; la que no existe es 404")
    void una() throws Exception {
        when(operaciones.ver(eq(TRANSACCION), any())).thenReturn(Optional.of(operacion(Optional.empty())));
        mvc.perform(get(UNA, TRANSACCION).with(Sesiones.como("SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titularId").doesNotExist());
        when(operaciones.ver(eq(TITULAR), any())).thenReturn(Optional.empty());
        mvc.perform(get(UNA, TITULAR).with(Sesiones.como("SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("403: el titular, un oficial de cumplimiento, otro servicio y una sesion sin permisos no leen")
    void otrosNoLeen() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR"),
                Sesiones.como("OFICIAL_CUMPLIMIENTO", "CUMPLIMIENTO_REPORTAR"),
                Sesiones.como("SERVICIO_ENTREGAS"),
                Sesiones.sinPermisos())) {
            mvc.perform(get(LISTA).param("despuesDe", "0").with(sesion)).andExpect(status().isForbidden());
            mvc.perform(get(UNA, TRANSACCION).with(sesion)).andExpect(status().isForbidden());
            mvc.perform(get(DE_UNA_PERSONA, TITULAR)
                            .param("desde", CUANDO.toString())
                            .with(sesion))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(operaciones);
    }

    @Test
    @DisplayName("401: sin token")
    void sinToken() throws Exception {
        mvc.perform(get(LISTA).param("despuesDe", "0")).andExpect(status().isUnauthorized());
        mvc.perform(get(UNA, TRANSACCION)).andExpect(status().isUnauthorized());
        mvc.perform(get(DE_UNA_PERSONA, TITULAR).param("desde", CUANDO.toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(operaciones);
    }

    @Test
    @DisplayName("400: sin despuesDe, con un limite fuera de rango o con un identificador que no es UUID")
    void entradaInvalida() throws Exception {
        var servicio = Sesiones.como("SERVICIO_CUMPLIMIENTO");
        mvc.perform(get(LISTA).with(servicio)).andExpect(status().isBadRequest());
        mvc.perform(get(LISTA).param("despuesDe", "0").param("limite", "501").with(servicio))
                .andExpect(status().isBadRequest());
        mvc.perform(get(UNA, "no-es-uuid").with(servicio)).andExpect(status().isBadRequest());
        mvc.perform(get(DE_UNA_PERSONA, TITULAR).with(servicio)).andExpect(status().isBadRequest());
        mvc.perform(get(DE_UNA_PERSONA, TITULAR).param("desde", "ayer").with(servicio))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(operaciones);
    }
}
