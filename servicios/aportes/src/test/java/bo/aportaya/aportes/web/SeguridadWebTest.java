package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SabanaDeSeguridadWeb;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Todas las rutas de aportes, barridas de una vez.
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

    // Sistemas › Proveedores y Webhooks: comparte controlador.
    @MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos consultarPlataforma;

    @MockitoBean
    private CU19ReembolsarPago cu19ReembolsarPago;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU19AprobarReembolso aprobacion;

    @MockitoBean
    private CU21CobrarAporte cu21CobrarAporte;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU21PagarConSaldo cu21PagarConSaldo;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.HechosDeGrupos hechosDeGrupos;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar cu173;

    @MockitoBean
    private CU99EnrutarProveedor cu99EnrutarProveedor;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU99ActivarProveedor activacion;

    @MockitoBean
    private ConsultarEstadoDelParticipante consultarEstadoDelParticipante;

    @MockitoBean
    private CU100RecibirWebhookPasarela cu100RecibirWebhookPasarela;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo generarObligaciones;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo consultarRecaudoDelPeriodo;

    // El controlador tambien responde el recaudo diario (CU-51, carril A · H8): sin este doble no carga.
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario recaudosDiarios;

    // El controlador tambien responde la primera cuota (R-GRP-20): sin este doble no carga.
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota primeraCuota;
}
