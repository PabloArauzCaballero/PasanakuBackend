package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.BuscarPorTelefono;
import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario;
import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.ConsultarNivelKyc;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.EmitirTokenDeInvitacion;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.ValidarTokenDeInvitacion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SabanaDeSeguridadWeb;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Todas las rutas de identidad, barridas de una vez.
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
@PruebaWeb(
        properties = {
            "aportaya.acceso.duracion-bloqueo=PT15M",
            "aportaya.acceso.intentos-maximos=3",
            "aportaya.acceso.vigencia-sesion=PT15M",
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento=",
        })
@Import(CookieDeRefresco.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo.class,
            bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.class,
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class,
            bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente.class,
            bo.aportaya.identidad.aplicacion.ConsultarPersonasParaCribado.class,
        })
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.class,
            bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador.class,
            bo.aportaya.identidad.aplicacion.CU195RegenerarRespaldos.class,
            bo.aportaya.identidad.aplicacion.CU08DarDeBaja.class,
            bo.aportaya.identidad.aplicacion.CU08RevisarAccesos.class,
            bo.aportaya.identidad.aplicacion.SolicitudesDeFicha.class,
            bo.aportaya.identidad.aplicacion.CU08InformeDeAccesos.class,
            bo.aportaya.identidad.aplicacion.ExportarUsuariosInternos.class,
            bo.aportaya.identidad.aplicacion.CU135GobernarRoles.class,
            bo.aportaya.identidad.aplicacion.CU136GobernarCuentasDeServicio.class,
            bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante.class,
            bo.aportaya.identidad.aplicacion.CU134GestionarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ExportarPadron.class,
            bo.aportaya.identidad.aplicacion.CU134LiberarEntrega.class,
            bo.aportaya.identidad.aplicacion.CU134ExplicarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ResolverApelacion.class,
            bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta.class,
            bo.aportaya.identidad.aplicacion.RecuperacionesDeAcceso.class,
            bo.aportaya.identidad.aplicacion.CambiarClaveDeCuenta.class,
            // MKT Ola 2 · L3: UsuariosDeSocioController (su matriz vive en UsuariosDeSocioControllerWebTest).
            bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio.class,
            bo.aportaya.identidad.socios.aplicacion.PersonasDeSocio.class
        })
class SeguridadWebTest extends SabanaDeSeguridadWeb {

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ExcepcionesDeSegregacion excepciones;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.AvisarASuperusuarios avisosASuperusuarios;

    @MockitoBean
    private RenovarSesion renovarSesion;

    // SesionController depende de EnrolarTotp desde F1.S3.M2 (enrolamiento del TOTP).
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EnrolarTotp enrolarTotp;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.RotarTotp rotarTotp;

    // SesionController depende de CerrarSesion desde 553bd786; sin doblarlo el
    // contexto de esta prueba no levantaba y las seis comprobaciones caian juntas.
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CerrarSesion cerrarSesion;

    // La subida de la foto del expediente es dependencia de UsuariosController desde
    // que existe el portal de riesgo: sin doblarla, el contexto de esta prueba no levanta.
    // El portal de riesgo tambien cuelga de la sabana de seguridad: sus rutas son las
    // que miran cedulas ajenas.
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsumirInvitacion consumirInvitacion;

    @MockitoBean
    private BuscarPorTelefono buscarPorTelefono;

    @MockitoBean
    private CU01RegistrarUsuario cu01RegistrarUsuario;

    @MockitoBean
    private SolicitarVerificacionCorreo solicitarVerificacionCorreo;

    @MockitoBean
    private ConfirmarVerificacionCorreo confirmarVerificacionCorreo;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarMiPerfil consultarMiPerfil;

    // H4.S3.M4: el alta firma el token de las fotos (AMB-F4) y kyc le pide a identidad titulares y la comprobacion del
    // correo. Sin doblarlos el contexto no levanta.
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EmitirTokenDeAlta tokenDeAlta;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarTitulares consultarTitulares;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConsultarNombreDelTitular nombreDelTitular;

    @MockitoBean
    private OperadorQueOrigina operadorQueOrigina;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ComprobarVerificacionDeCorreo comprobarCorreo;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU07FotoDePerfil fotoDePerfil;

    @MockitoBean
    private CU04Autenticar cu04Autenticar;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU04StepUp cu04StepUp;

    @MockitoBean
    private EmitirAcceso emitirAcceso;

    @MockitoBean
    private EmitirTokenDeInvitacion emitirTokenDeInvitacion;

    @MockitoBean
    private ValidarTokenDeInvitacion validarTokenDeInvitacion;

    @MockitoBean
    private ConsultarNivelKyc consultarNivelKyc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.GestionarUsuariosInternos gestionarUsuariosInternos;

    // UsuariosInternosController resuelve nombres de operadores desde 2026-11-24 (CU-132).
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ResolverNombresDeUsuariosInternos resolverNombresDeUsuariosInternos;

    // El listado paginado de personal interno tiene su caso de uso desde GU-17 (2026-11-24).
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ListarUsuariosInternos listarUsuariosInternos;

    // CU-09 §4-§5: la persona que olvido su clave.
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU09PedirClaveOlvidada pedirClaveOlvidada;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda recuperarConAyuda;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU09FrenarRecuperacionAsistida frenarRecuperacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU09DecidirRecuperacionAsistida decidirRecuperacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU09ConfirmarClaveOlvidada confirmarClaveOlvidada;

    // CU-194: el operador que confirma el correo de su cuenta.
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConfirmarMiCorreo confirmarMiCorreo;
}
