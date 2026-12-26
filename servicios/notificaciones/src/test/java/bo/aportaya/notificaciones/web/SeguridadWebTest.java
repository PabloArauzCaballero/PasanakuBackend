package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.aplicacion.CU82ProcesarRespuesta;
import bo.aportaya.notificaciones.aplicacion.ConsultarSupresion;
import bo.aportaya.notificaciones.aplicacion.SolicitarAviso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SabanaDeSeguridadWeb;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Todas las rutas de notificaciones, barridas de una vez.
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
    private bo.aportaya.notificaciones.aplicacion.RevisarPlantillas revisarPlantillas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria estadoDeLaMensajeria;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria altaDeProveedor;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores operacionDeProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GobernarProveedores gobernarProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.VigilarAlarmas vigilarAlarmas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarCanalPush gestionarCanalPush;

    @MockitoBean
    private CU82ProcesarRespuesta cu82ProcesarRespuesta;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarMensajeria consultarMensajeria;

    @MockitoBean
    private ConsultarSupresion consultarSupresion;

    @MockitoBean
    private SolicitarAviso solicitarAviso;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos gestionarAvisosInternos;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.CU180GestionarCampanaPush cu180GestionarCampanaPush;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush cu182MedirCampanaPush;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.CU184LeerMisAvisos cu184LeerMisAvisos;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.CambiarPoliticaDeAvisos cambiarPoliticaDeAvisos;
}
