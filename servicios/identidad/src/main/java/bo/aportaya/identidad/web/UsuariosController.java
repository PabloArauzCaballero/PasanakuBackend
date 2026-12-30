package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.BuscarPorTelefono;
import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario;
import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.ConsultarMiPerfil;
import bo.aportaya.identidad.aplicacion.ConsultarNivelKyc;
import bo.aportaya.identidad.aplicacion.ConsumirInvitacion;
import bo.aportaya.identidad.aplicacion.EmitirTokenDeAlta;
import bo.aportaya.identidad.aplicacion.EmitirTokenDeInvitacion;
import bo.aportaya.identidad.aplicacion.SolicitarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.ValidarTokenDeInvitacion;
import bo.aportaya.identidad.web.generado.modelo.ConfirmacionVerificacionCorreo;
import bo.aportaya.identidad.web.generado.modelo.EntradaBusquedaPorTelefono;
import bo.aportaya.identidad.web.generado.modelo.EntradaRegistro;
import bo.aportaya.identidad.web.generado.modelo.EntradaTokenDeInvitacion;
import bo.aportaya.identidad.web.generado.modelo.EntradaValidacionInvitacion;
import bo.aportaya.identidad.web.generado.modelo.NivelKyc;
import bo.aportaya.identidad.web.generado.modelo.SalidaRegistro;
import bo.aportaya.identidad.web.generado.modelo.SalidaTokenDeInvitacion;
import bo.aportaya.identidad.web.generado.modelo.SalidaValidacionInvitacion;
import bo.aportaya.identidad.web.generado.modelo.SolicitudVerificacionCorreo;
import bo.aportaya.identidad.web.generado.modelo.UsuarioEncontrado;
import bo.aportaya.identidad.web.generado.modelo.VerificacionCorreoConfirmada;
import bo.aportaya.identidad.web.generado.modelo.VerificacionCorreoSolicitada;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * La pagina de CU-01: traduce y delega, sin logica.
 *
 * <p>Devuelve {@code 202} y no {@code 201}. **No promete la billetera**: esa la abre
 * `nucleo-financiero` al consumir el evento, y decir aca que ya esta abierta seria
 * decirle al cliente que tiene algo que todavia nadie abrio.
 */
@RestController
public class UsuariosController extends PerfilController {

    /** El «usuario» del contexto mientras todavia no hay usuario. */
    private static final UUID PROCESO_DE_ALTA = UUID.fromString("00000000-0000-4000-8000-000000000001");

    private final CU01RegistrarUsuario cu01;
    private final EmitirTokenDeInvitacion tokens;
    private final ValidarTokenDeInvitacion validacionDeInvitacion;
    private final BuscarPorTelefono busqueda;
    private final ConsultarNivelKyc nivelesKyc;
    private final SolicitarVerificacionCorreo solicitarCorreo;
    private final ConfirmarVerificacionCorreo confirmarCorreo;
    private final SesionDeLaPeticion sesion;
    private final HttpServletRequest peticion;
    private final String pimienta;
    private final HuellasDeDocumento huellas;

    public UsuariosController(
            CU01RegistrarUsuario cu01,
            EmitirTokenDeInvitacion tokens,
            ValidarTokenDeInvitacion validacionDeInvitacion,
            ConsumirInvitacion consumo,
            BuscarPorTelefono busqueda,
            ConsultarNivelKyc nivelesKyc,
            SolicitarVerificacionCorreo solicitarCorreo,
            ConfirmarVerificacionCorreo confirmarCorreo,
            ConsultarMiPerfil miPerfil,
            SesionDeLaPeticion sesion,
            HttpServletRequest peticion,
            @Value("${aportaya.seguridad.pimienta}") String pimienta,
            @Value("${aportaya.seguridad.clave-huella-documento:}") String claveDeHuella,
            EmitirTokenDeAlta tokenDeAlta) {
        super(consumo, sesion, peticion, miPerfil, tokenDeAlta);
        this.cu01 = cu01;
        this.tokens = tokens;
        this.validacionDeInvitacion = validacionDeInvitacion;
        this.busqueda = busqueda;
        this.nivelesKyc = nivelesKyc;
        this.solicitarCorreo = solicitarCorreo;
        this.confirmarCorreo = confirmarCorreo;
        this.sesion = sesion;
        this.peticion = peticion;
        this.pimienta = pimienta;
        this.huellas = new HuellasDeDocumento(claveDeHuella);
    }

    /** Retirada: el telefono viajaba en la URL (90.2.2). No mira lo que llego. */
    @Deprecated
    @Override
    @Permiso("SERVICIO_GRUPOS")
    public ResponseEntity<Void> buscarPorTelefono() {
        throw new OperacionRetirada(
                CodigoError.de(69, 21), "Esta consulta se retiro: el telefono va en el cuerpo de la busqueda nueva.");
    }

    /** Con el telefono en el cuerpo: una URL queda en logs y proxies (90.2.2). */
    @Override
    @Permiso("SERVICIO_GRUPOS")
    public ResponseEntity<UsuarioEncontrado> buscarUsuarioPorTelefono(EntradaBusquedaPorTelefono cuerpo) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-69", "busqueda");
        var encontrado = busqueda.ejecutar(cuerpo.getTelefono(), sesion.actual(), OrigenDeLaPeticion.ip());
        var respuesta = new UsuarioEncontrado();
        respuesta.setExiste(encontrado.isPresent());
        encontrado.ifPresent(respuesta::setUsuarioId);
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    @PermisoAlternativo(EmisorDeInvitacion.SERVICIO)
    public ResponseEntity<SalidaTokenDeInvitacion> emitirTokenDeInvitacion(
            UUID idempotencyKey, EntradaTokenDeInvitacion cuerpo) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso(
                "CU-69", cuerpo.getCanal().getValue());
        // F1.L4.M19: pertenecer al grupo, no solo tener el permiso. Antes de abrir la transaccion de emision.
        // Si lo pide grupos con su identidad de servicio, ya comprobo que esa persona administra ese grupo.
        var quienLlama = sesion.comoServicio(EmisorDeInvitacion.SERVICIO);
        var emisor = EmisorDeInvitacion.de(quienLlama, cuerpo.getEmisorId());
        if (!EmisorDeInvitacion.loPideGrupos(quienLlama)) tokens.exigirMiembro(cuerpo.getGrupoId(), emisor);
        String agente = agente();
        var emitido = tokens.ejecutar(
                new EmitirTokenDeInvitacion.Entrada(
                        idempotencyKey,
                        cuerpo.getGrupoId(),
                        cuerpo.getTelefonoDestino(),
                        cuerpo.getCanal().getValue(),
                        ip(),
                        agente.substring(0, Math.min(255, agente.length()))),
                emisor);
        var respuesta = new SalidaTokenDeInvitacion();
        respuesta.setTokenId(emitido.tokenId());
        respuesta.setToken(emitido.token());
        respuesta.setExpiraEn(emitido.expiraEn());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaValidacionInvitacion> validarTokenDeInvitacion(EntradaValidacionInvitacion cuerpo) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-69", "validar-enlace");
        boolean valido = validacionDeInvitacion.ejecutar(
                cuerpo.getTokenId(),
                cuerpo.getToken(),
                cuerpo.getTelefonoE164(),
                cuerpo.getKycMinimo().getValue(),
                sesion.actual());
        return ResponseEntity.ok(new SalidaValidacionInvitacion().valido(valido));
    }

    /** Cada quien lee su nivel; el de otra persona lo leen solo backoffice o el sistema. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<NivelKyc> consultarNivelKyc(UUID usuarioId) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-02", "nivel-kyc");
        var nivel = nivelesKyc.ejecutar(usuarioId, sesion.actual());
        return ResponseEntity.ok(new NivelKyc(usuarioId, NivelKyc.NivelEnum.fromValue(nivel)));
    }

    @Override
    @Publico("CU-01: el alta ocurre antes de que exista la sesion")
    public ResponseEntity<SalidaRegistro> registrarUsuario(UUID idempotencyKey, EntradaRegistro cuerpo) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-01", "alta");
        var salida = cu01.ejecutar(MapeoDelAlta.mapear(cuerpo, pimienta, huellas, ip(), agente()), contextoDelAlta());
        var paraLasFotos = tokenDeAlta.emitir(salida.usuarioId());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new SalidaRegistro(
                                salida.usuarioId(),
                                SalidaRegistro.EstadoEnum.fromValue(
                                        salida.estado().name()))
                        .tokenDeAlta(paraLasFotos.token())
                        .tokenDeAltaVenceEn(paraLasFotos.venceEn().atOffset(ZoneOffset.UTC)));
    }

    @Override
    @Publico("CU-01: el codigo se solicita antes de crear la cuenta")
    public ResponseEntity<VerificacionCorreoSolicitada> solicitarVerificacionCorreo(
            UUID idempotencyKey, SolicitudVerificacionCorreo cuerpo) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-01", "correo");
        var salida = solicitarCorreo.ejecutar(
                cuerpo.getCorreo(), idempotencyKey, OrigenDeLaPeticion.real(peticion), agente(), contextoDelAlta());
        return ResponseEntity.accepted()
                .body(new VerificacionCorreoSolicitada(
                        salida.verificacionId(), salida.destinoEnmascarado(), salida.expiraEn()));
    }

    @Override
    @Publico("CU-01: el codigo se confirma antes de crear la cuenta")
    public ResponseEntity<VerificacionCorreoConfirmada> confirmarVerificacionCorreo(
            UUID verificacionId, ConfirmacionVerificacionCorreo cuerpo) {
        bo.aportaya.plataforma.web.traza.Traza.marcarCasoDeUso("CU-01", "confirmar-correo");
        var resultado = confirmarCorreo.ejecutar(
                verificacionId, cuerpo.getCorreo(), cuerpo.getCodigo(), ip(), agente(), contextoDelAlta());
        var confirmada = new VerificacionCorreoConfirmada(resultado.verificada());
        confirmada.setOnboardingIncompleto(resultado.onboardingIncompleto());
        if (resultado.borrador() != null) {
            confirmada.setBorrador(MapeoDelBorrador.aModelo(resultado.borrador()));
        }
        return ResponseEntity.ok(confirmada);
    }

    /**
     * El alta es la unica operacion que corre sin sesion previa: el contexto es el
     * del sistema, y las politicas de fila del rol {@code sistema} son las que
     * permiten escribir la fila de alguien que todavia no existe.
     */
    private ContextoSesion contextoDelAlta() {
        return ContextoSesion.deSistema(
                PROCESO_DE_ALTA,
                new bo.aportaya.plataforma.dominio.Traza(bo.aportaya.plataforma.web.traza.Traza.actual()));
    }
}
