package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SabanaDeSeguridadWeb;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Todas las rutas de nucleo-financiero, barridas de una vez.
 *
 * <p>Sin controladores declarados: el corte carga <b>todos</b> los del servicio, y por
 * eso un controlador nuevo entra a la sabana el dia que se escribe, sin que nadie tenga
 * que acordarse de agregarlo aca. Es la unica forma de que una matriz de seguridad no
 * envejezca.
 *
 * <p>Los casos de uso van doblados porque lo que se prueba es la guardia, no el caso:
 * la peticion tiene que morir en el {@code 401} o el {@code 403} <b>antes</b> de
 * llegar a ellos, y un doble que nunca se llama es la prueba de que asi fue.
 */
@PruebaWeb
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class SeguridadWebTest extends SabanaDeSeguridadWeb {

    // EJEC10: la lectura de un retiro por id tiene su propia prueba (RetiroPorIdWebTest).

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro consultarRetiroPorId;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga consultarRecargaPorId;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas bandejaDeRecargasMock;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto cu15DescargarExtracto;

    @MockitoBean
    private CU10RecargarSaldo cu10RecargarSaldo;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor recargasConProveedor;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.PagoDeRecargaDePrueba pagoDeRecargaDePrueba;

    @MockitoBean
    private CU11RetirarSaldo cu11RetirarSaldo;

    // El controlador tambien lee los movimientos recientes: sin este doble el contexto no carga.
    @MockitoBean
    private ConsultarMovimientosBilletera consultasDeMovimientos;

    @MockitoBean
    private CU13RetenerSaldo cu13RetenerSaldo;

    @MockitoBean
    private CU14ReversarTransaccion cu14ReversarTransaccion;

    @MockitoBean
    private CU15EmitirExtracto cu15EmitirExtracto;

    @MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera interesEnLaBilletera;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso rechazarReverso;

    @MockitoBean
    private CU17BloquearPorAutoridad cu17BloquearPorAutoridad;

    @MockitoBean
    private ConsultarSaldo consultarSaldo;

    @MockitoBean
    private CotizadorDeComision cotizadorDeComision;

    @MockitoBean
    private MovimientosDeLaBilletera movimientosDeLaBilletera;

    @MockitoBean
    private SegundoFactor segundoFactor;

    @MockitoBean
    private FondeoDeLaBilletera fondeo;

    @MockitoBean
    private QrDeLaBilletera qrDeLaBilletera;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria consultarTesoreria;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CU50ConciliarCustodia cu50ConciliarCustodia;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad cierreDiarioDesdeContabilidad;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.dominio.puertos.RecaudoDelDia recaudoDelDia;
}
