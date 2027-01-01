package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SabanaDeSeguridadWeb;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Todas las rutas de entregas, barridas de una vez.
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
class SeguridadWebTest extends SabanaDeSeguridadWeb {

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RetomarEntregaFallida retomas;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar cu18ListarCuentasPorVerificar;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas consultarEstadoDeLasFirmas;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCobro consultarMiCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada confirmadas;

    @MockitoBean
    private CU18RegistrarCuentaDestino cu18RegistrarCuentaDestino;

    @MockitoBean
    private CU22LiquidarEntrega cu22LiquidarEntrega;

    @MockitoBean
    private CU22EntregarPozoCompleto cu22EntregarPozoCompleto;

    @MockitoBean
    private CU28EmitirDesembolso cu28EmitirDesembolso;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU28AnularOrden cu28AnularOrden;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador cu18VerificarPorOperador;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada reenviarEntregaRechazada;

    @MockitoBean
    private TitularDeLaBilletera titularDeLaBilletera;

    /** CORR-A H2: el controlador los inyecta; aca no se ejercitan (ver {@code CuentaDeCobroWebTest}). */
    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro consultarMiCuentaDeCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba verificacionDeCuentaDePrueba;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir porDecidir;

    @MockitoBean
    private MedidaDeCuenta medidaDeCuenta;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarDesembolsos consultarDesembolsos;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEntregas consultarEntregas;
}
