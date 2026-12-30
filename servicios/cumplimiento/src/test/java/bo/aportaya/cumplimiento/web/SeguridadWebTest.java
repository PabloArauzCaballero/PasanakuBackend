package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep;
import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato;
import bo.aportaya.cumplimiento.aplicacion.CU05ConsultarContratosVigentes;
import bo.aportaya.cumplimiento.aplicacion.CU46VerificarAlcance;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52ResponderReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU54RegistrarRiesgoOperativo;
import bo.aportaya.cumplimiento.aplicacion.CU55GestionarIncidente;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarEfectoDelReclamo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SabanaDeSeguridadWeb;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Todas las rutas de cumplimiento, barridas de una vez.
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
    private CribadosDePersonasWeb cribadosDePersonas;

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas controlDePersonas;

    @MockitoBean
    private OperacionesUifWeb operacionesUif;

    @MockitoBean
    private CU02ElevarDiligencia cu02ElevarDiligencia;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU02ConfirmarSegundaRevision cu02ConfirmarSegundaRevision;

    @MockitoBean
    private CU03DeclararPep cu03DeclararPep;

    @MockitoBean
    private CU05AceptarContrato cu05AceptarContrato;

    @MockitoBean
    private CU05ConsultarContratosVigentes cu05ConsultarContratosVigentes;

    @MockitoBean
    private CU46VerificarAlcance cu46VerificarAlcance;

    @MockitoBean
    private CU54RegistrarRiesgoOperativo cu54RegistrarRiesgoOperativo;

    @MockitoBean
    private CU55GestionarIncidente cu55GestionarIncidente;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.ConsultarBandejasLft bandejasLft;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44InvestigarYReportar cu44;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44DecidirComoRevisor decisionLft;

    @MockitoBean
    private ConsultarEfectoDelReclamo consultarEfectoDelReclamo;

    // La bandeja, la ficha y la respuesta de CU-52 (backoffice carril A · H3) viven en el mismo controlador.
    @MockitoBean
    private ConsultarBandejaDeReclamos bandejaDeReclamos;

    @MockitoBean
    private CU52AtenderReclamo cu52;

    @MockitoBean
    private CU52ResponderReclamo respuestas;

    // Las colas del backoffice (carril A · H9) cuelgan del controlador: sin este doble no carga.
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private TableroDeCumplimientoWeb tableroDeCumplimiento;

    // Las acciones del backoffice (carril A · H9) cuelgan de los controladores: sin este doble no cargan.
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private AccionesDeCumplimientoWeb accionesDeCumplimiento;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private AfectadosPorIncidenteWeb afectadosPorIncidente;

    // MKT Ola 2 · L3: los casos de uso de CribadosController (su matriz vive en CribadosControllerWebTest).
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte cu143Cribar;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado cu143Consultar;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia cu143Decidir;

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas liberarSalidas;
}
