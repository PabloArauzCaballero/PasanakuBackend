package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13ReclamoDeCompra;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * CORR-C H5 · contrato del lado PRODUCTOR de lo que {@code publicidad} le pide a nucleo por una compra a un aliado
 * ({@code marcarEjecucionPendiente}, {@code pagarAlAliado}) y su matriz de autorizacion negativa (regla 80.2.3): sin
 * token 401; un participante con {@code BILLETERA_OPERAR}, tesoreria u otro servicio reciben 403 y el caso de uso nunca
 * se invoca; {@code SERVICIO_PUBLICIDAD} si. La respuesta no trae saldos de la persona (respuesta minima).
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@MockitoBean(
        types = {
            CU13LiberarRetencionDelMercado.class,
            RecargasConProveedor.class,
            ConsultarRetiro.class,
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga.class,
            bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas.class
        })
class PagoAlAliadoWebTest {

    private static final UUID CUENTA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000001");
    private static final UUID RETENCION = UUID.fromString("eeeeeeee-0000-4000-8000-000000000002");
    private static final UUID TRANSACCION = UUID.fromString("eeeeeeee-0000-4000-8000-000000000003");
    private static final String CLAVE = "eeeeeeee-0000-4000-8000-0000000000ff";

    @MockitoBean
    private CU13PagarAlAliado pagoAlAliado;

    @MockitoBean
    private CU13ReclamoDeCompra reclamos;

    private static final String DEBITO =
            """
            {"retencionId":"eeeeeeee-0000-4000-8000-000000000002","monto":{"monto":"300.00","moneda":"BOB"}}
            """;
    private static final String RESCATE =
            """
            {"cuentaBilleteraId":"eeeeeeee-0000-4000-8000-000000000001","monto":{"monto":"300.00","moneda":"BOB"},
             "referenciaId":"eeeeeeee-0000-4000-8000-000000000004"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarSaldo saldos;

    @MockitoBean
    private CU10RecargarSaldo cu10;

    @MockitoBean
    private CU11RetirarSaldo cu11;

    // El controlador tambien lee los movimientos recientes: sin este doble el contexto no carga.
    @MockitoBean
    private ConsultarMovimientosBilletera consultasDeMovimientos;

    @MockitoBean
    private CU13RetenerSaldo cu13;

    @MockitoBean
    private CU14ReversarTransaccion cu14;

    @MockitoBean
    private CU15EmitirExtracto cu15;

    @MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera interesEnLaBilletera;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso rechazarReverso;

    @MockitoBean
    private CU17BloquearPorAutoridad cu17;

    @MockitoBean
    private MovimientosDeLaBilletera movimientos;

    @MockitoBean
    private CotizadorDeComision cotizador;

    @MockitoBean
    private SegundoFactor segundoFactor;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion cotizaciones;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CuentaPropia cuentaPropia;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.OrdenesExistentes existentes;

    @MockitoBean
    private QrDeLaBilletera qrDeLaBilletera;

    private static final String PAGO = "/billetera/retenciones/{id}/pago-a-aliado";
    private static final String MARCA = "/billetera/retenciones/{id}/ejecucion-pendiente";
    private static final String LIBERACION = "/billetera/retenciones/{id}/liberacion-de-compra";

    private static final String RECLAMO = "/billetera/retenciones/{id}/reclamo";
    private static final String RESOLUCION = "/billetera/retenciones/{id}/reclamo/resolucion";
    private static final UUID EL_RECLAMO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000005");
    private static final String CONGELAR = "{\"reclamoId\":\"" + EL_RECLAMO + "\"}";
    private static final String RESOLVER = "{\"reclamoId\":\"" + EL_RECLAMO + "\",\"aFavorDe\":\"CLIENTE\"}";

    @Test
    @DisplayName("200: SERVICIO_PUBLICIDAD congela y resuelve un reclamo; abierto no dice a favor de quién")
    void reclamoDelServicio() throws Exception {
        when(reclamos.congelar(eq(RETENCION), eq(EL_RECLAMO), any()))
                .thenReturn(new CU13ReclamoDeCompra.SalidaReclamo(RETENCION, EL_RECLAMO, null, null));
        when(reclamos.resolver(
                        eq(RETENCION), eq(EL_RECLAMO), eq(CU13ReclamoDeCompra.AFavorDe.CLIENTE), eq(CLAVE), any()))
                .thenReturn(new CU13ReclamoDeCompra.SalidaReclamo(
                        RETENCION,
                        EL_RECLAMO,
                        CU13ReclamoDeCompra.AFavorDe.CLIENTE,
                        java.time.OffsetDateTime.parse("2026-12-25T10:00:00Z")));

        mvc.perform(post(RECLAMO, RETENCION)
                        .header("Idempotency-Key", CLAVE)
                        .contentType("application/json")
                        .content(CONGELAR)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reclamoId").value(EL_RECLAMO.toString()))
                .andExpect(jsonPath("$.aFavorDe").doesNotExist());
        mvc.perform(post(RESOLUCION, RETENCION)
                        .header("Idempotency-Key", CLAVE)
                        .contentType("application/json")
                        .content(RESOLVER)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aFavorDe").value("CLIENTE"))
                .andExpect(jsonPath("$.saldoDisponible").doesNotExist());
    }

    @Test
    @DisplayName("400: una decisión que no es NEGOCIO ni CLIENTE no llega al caso de uso")
    void decisionDesconocida() throws Exception {
        mvc.perform(post(RESOLUCION, RETENCION)
                        .header("Idempotency-Key", CLAVE)
                        .contentType("application/json")
                        .content(RESOLVER.replace("CLIENTE", "SOPORTE"))
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(reclamos);
    }

    @Test
    @DisplayName(
            "401 sin token y 403 a la persona, a soporte y a otro servicio: nadie más congela ni resuelve un reclamo")
    void reclamoDeOtros() throws Exception {
        mvc.perform(conCuerpo(post(RECLAMO, RETENCION), CONGELAR)).andExpect(status().isUnauthorized());
        mvc.perform(conCuerpo(post(RESOLUCION, RETENCION), RESOLVER)).andExpect(status().isUnauthorized());
        for (var quien : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
            Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR", "BILLETERA_VER"),
            Sesiones.como("SOPORTE", "TICKET_ATENDER"),
            Sesiones.como("SERVICIO_INVERSIONES")
        }) {
            mvc.perform(conCuerpo(post(RECLAMO, RETENCION), CONGELAR).with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(conCuerpo(post(RESOLUCION, RETENCION), RESOLVER).with(quien))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(reclamos);
    }

    private static MockHttpServletRequestBuilder conCuerpo(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.header("Idempotency-Key", CLAVE)
                .contentType("application/json")
                .content(cuerpo);
    }

    @Test
    @DisplayName("200: SERVICIO_PUBLICIDAD libera (cancela) la retención de una compra; responde el cierre")
    void liberaElServicio() throws Exception {
        when(pagoAlAliado.liberar(eq(RETENCION), any()))
                .thenReturn(new CU13RetenerSaldo.SalidaCierre(
                        RETENCION, "LIBERADA", Dinero.de("500.00", Moneda.BOB), Dinero.cero(Moneda.BOB)));
        mvc.perform(post(LIBERACION, RETENCION)
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retencionId").value(RETENCION.toString()))
                .andExpect(jsonPath("$.estado").value("LIBERADA"));
    }

    @Test
    @DisplayName(
            "200: SERVICIO_PUBLICIDAD paga; la respuesta trae lo del aliado y la comisión como cadena, sin saldos de la persona")
    void pagaElServicio() throws Exception {
        when(pagoAlAliado.pagar(eq(RETENCION), eq(CLAVE), any()))
                .thenReturn(new CU13PagarAlAliado.SalidaPago(
                        TRANSACCION, RETENCION, Dinero.de("120.00", Moneda.BOB), Dinero.cero(Moneda.BOB), false));
        mvc.perform(post(PAGO, RETENCION).header("Idempotency-Key", CLAVE).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaccionId").value(TRANSACCION.toString()))
                .andExpect(jsonPath("$.montoAlAliado.monto").value("120.00"))
                .andExpect(jsonPath("$.comision.monto").value("0.00"))
                .andExpect(jsonPath("$.saldoDisponible").doesNotExist());
    }

    @Test
    @DisplayName("204: SERVICIO_PUBLICIDAD marca la ejecución pendiente")
    void marcaElServicio() throws Exception {
        mvc.perform(post(MARCA, RETENCION).header("Idempotency-Key", CLAVE).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName(
            "403: participante con BILLETERA_OPERAR, tesorería y otro servicio no pagan, no marcan ni liberan; el caso de uso no se invoca")
    void otrosNo() throws Exception {
        for (var quien : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
            Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR", "BILLETERA_VER"),
            Sesiones.como("TESORERIA"),
            Sesiones.como("SERVICIO_INVERSIONES")
        }) {
            mvc.perform(post(PAGO, RETENCION).header("Idempotency-Key", CLAVE).with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(post(MARCA, RETENCION).header("Idempotency-Key", CLAVE).with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(post(LIBERACION, RETENCION)
                            .header("Idempotency-Key", CLAVE)
                            .with(quien))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/billetera/retenciones-de-compra/{compraId}", RETENCION)
                            .with(quien))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(pagoAlAliado);
    }

    @Test
    @DisplayName("401: sin token no se paga, no se marca ni se libera")
    void sinToken() throws Exception {
        mvc.perform(post(PAGO, RETENCION).header("Idempotency-Key", CLAVE)).andExpect(status().isUnauthorized());
        mvc.perform(post(MARCA, RETENCION).header("Idempotency-Key", CLAVE)).andExpect(status().isUnauthorized());
        mvc.perform(post(LIBERACION, RETENCION).header("Idempotency-Key", CLAVE))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/billetera/retenciones-de-compra/{compraId}", RETENCION))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(pagoAlAliado);
    }
}
