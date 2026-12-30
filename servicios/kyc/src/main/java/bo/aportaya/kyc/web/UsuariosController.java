package bo.aportaya.kyc.web;

import bo.aportaya.kyc.aplicacion.CU02ActualizarFechaExpiracion;
import bo.aportaya.kyc.aplicacion.CU02ConsultarEstadoDeVerificacion;
import bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente;
import bo.aportaya.kyc.aplicacion.CU02IniciarVerificacion;
import bo.aportaya.kyc.aplicacion.CU02PedirNivelCompleto;
import bo.aportaya.kyc.aplicacion.GuardarBorradorOnboarding;
import bo.aportaya.kyc.aplicacion.VerificarTitularidad;
import bo.aportaya.kyc.dominio.NivelCompleto;
import bo.aportaya.kyc.web.generado.UsuariosApi;
import bo.aportaya.kyc.web.generado.modelo.ArchivoDelExpediente;
import bo.aportaya.kyc.web.generado.modelo.BorradorOnboarding;
import bo.aportaya.kyc.web.generado.modelo.CaraDelExpediente;
import bo.aportaya.kyc.web.generado.modelo.Documento;
import bo.aportaya.kyc.web.generado.modelo.EntradaTitularidad;
import bo.aportaya.kyc.web.generado.modelo.EstadoDeVerificacion;
import bo.aportaya.kyc.web.generado.modelo.FechaExpiracionDocumento;
import bo.aportaya.kyc.web.generado.modelo.NivelCompletoDeVerificacion;
import bo.aportaya.kyc.web.generado.modelo.SalidaTitularidad;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * El expediente de identidad (CU-02) bajo {@code /usuarios/{usuarioId}/...}: las fotos durante el alta, el estado de la
 * verificacion, la fecha del documento, abrir la verificacion diferida, el cotejo de titularidad y el borrador del alta.
 *
 * <p>H4.S3.M4: son las operaciones de kyc que en identidad vivian repartidas entre {@code ExpedienteController} y
 * {@code UsuariosController} (las rutas publicas no cambian; Kong manda la subruta mas especifica a kyc). Aca entran en
 * una sola clase: sin el alta, la cuenta ni las invitaciones, ya no hace falta partirla para el barrido de 300 lineas.
 */
@RestController
public class UsuariosController implements UsuariosApi {

    private final CU02GuardarFotoDelExpediente fotos;
    private final CU02ConsultarEstadoDeVerificacion estadoDeVerificacion;
    private final CU02ActualizarFechaExpiracion actualizarFechaExpiracion;
    private final CU02IniciarVerificacion iniciarVerificacion;
    private final VerificarTitularidad titularidad;
    private final CU02PedirNivelCompleto nivelCompleto;
    private final GuardarBorradorOnboarding guardarBorrador;
    private final SesionDeLaPeticion sesion;
    private final Reloj reloj;
    private final TitularDelExpediente titular;
    private final LimiteDeConsultas limiteDeTitularidad;
    private final String pimienta;
    private final HuellasDeDocumento huellas;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public UsuariosController(
            CU02GuardarFotoDelExpediente fotos,
            CU02ConsultarEstadoDeVerificacion estadoDeVerificacion,
            CU02ActualizarFechaExpiracion actualizarFechaExpiracion,
            CU02IniciarVerificacion iniciarVerificacion,
            VerificarTitularidad titularidad,
            CU02PedirNivelCompleto nivelCompleto,
            GuardarBorradorOnboarding guardarBorrador,
            TokenDeAltaFirmado tokenDeAlta,
            SesionDeLaPeticion sesion,
            Reloj reloj,
            @Value("${aportaya.seguridad.pimienta}") String pimienta,
            @Value("${aportaya.seguridad.clave-huella-documento:}") String claveDeHuella,
            @Value("${aportaya.titularidad.consultas-por-minuto:120}") int titularidadPorMinuto) {
        this.fotos = fotos;
        this.estadoDeVerificacion = estadoDeVerificacion;
        this.actualizarFechaExpiracion = actualizarFechaExpiracion;
        this.iniciarVerificacion = iniciarVerificacion;
        this.titularidad = titularidad;
        this.nivelCompleto = nivelCompleto;
        this.guardarBorrador = guardarBorrador;
        this.sesion = sesion;
        this.reloj = reloj;
        this.pimienta = pimienta;
        this.huellas = new HuellasDeDocumento(claveDeHuella);
        this.titular = new TitularDelExpediente(tokenDeAlta, sesion);
        this.limiteDeTitularidad = new LimiteDeConsultas(reloj, titularidadPorMinuto, Duration.ofMinutes(1));
    }

    /**
     * La foto del documento o la prueba de vida. Va al servidor de archivos y en
     * la fila queda la clave del objeto: el binario nunca se sirve directo ni se guarda
     * en el disco del contenedor, que se reemplaza — y la evidencia legal no.
     *
     * <p>Sin sesion exigida porque estas fotos se sacan durante el registro, cuando todavia no
     * hay sesion que presentar; pero NO es una ruta abierta: el {@code usuarioId} de la URL no
     * autoriza nada. Escribe en el expediente solo quien presenta el token que le dio SU alta
     * (cabecera {@code Token-De-Alta}) o quien tiene sesion propia. Todo lo demas es el mismo
     * 403, exista o no ese usuario.
     */
    @Override
    @Publico("CU-02: se sube durante el alta, sin sesion; exige el token de alta del propio usuario o su sesion")
    public ResponseEntity<ArchivoDelExpediente> subirDocumento(
            UUID usuarioId, UUID idempotencyKey, String cara, MultipartFile archivo, String tokenDeAltaPresentado) {
        titular.exigir(usuarioId, tokenDeAltaPresentado);
        try (var datos = archivo.getInputStream()) { // se cierra tambien ante un rechazo
            var guardado = fotos.ejecutar(
                    usuarioId,
                    CU02GuardarFotoDelExpediente.Cara.valueOf(cara),
                    datos,
                    archivo.getSize(),
                    archivo.getOriginalFilename(),
                    Traza.actual());
            var salida = new ArchivoDelExpediente()
                    .cara(ArchivoDelExpediente.CaraEnum.fromValue(cara))
                    .claveObjeto(guardado.clave().toString())
                    .hashArchivo(guardado.hashSha256())
                    .tipoMime(guardado.tipoMime())
                    .bytes(guardado.bytes());
            return ResponseEntity.status(201).body(salida);
        } catch (java.io.IOException e) {
            throw new ErrorDeDominio("Se corto la subida de la foto. Probá de nuevo.", e);
        }
    }

    /**
     * Estado mínimo para que quien aún no puede iniciar sesión siga su verificación.
     *
     * <p>Sin sesión obligatoria, pero el {@code usuarioId} de la URL no autoriza nada: lo consulta
     * solo quien presenta el token que le dio SU alta (cabecera {@code Token-De-Alta}) o quien tiene
     * sesión propia. Todo lo demás es el mismo 403, exista o no ese usuario, y se decide ANTES de
     * leer el expediente. {@code motivoRechazo} es texto de quien revisó: solo sale cuando el estado
     * es RECHAZADA (a quien le rechazan la cuenta le corresponde saber por qué) y nunca antes.
     */
    @Override
    @Publico(
            "CU-02: quien acaba de registrarse consulta su expediente; exige el token de alta del propio usuario o su sesion")
    public ResponseEntity<EstadoDeVerificacion> consultarEstadoDeVerificacion(
            UUID usuarioId, String tokenDeAltaPresentado) {
        titular.exigir(usuarioId, tokenDeAltaPresentado);
        Traza.marcarCasoDeUso("CU-02", usuarioId.toString());
        var expediente = estadoDeVerificacion.ejecutar(usuarioId, ip(), Traza.actual());
        var estado = EstadoDeVerificacion.EstadoEnum.fromValue(expediente.estado());
        var salida = new EstadoDeVerificacion()
                .verificacionId(expediente.verificacionId())
                .estado(estado)
                .fechaExpiracionDocumento(expediente.fechaExpiracionDocumento())
                .motivoRechazo(estado == EstadoDeVerificacion.EstadoEnum.RECHAZADA ? expediente.motivoRechazo() : null);
        expediente.fotos().forEach(f -> salida.addFotosItem(CaraDelExpediente.fromValue(f)));
        return ResponseEntity.ok(salida);
    }

    /** Fecha del documento aportada por el titular; la aprobación permanece en manos de la revisión humana. */
    @Override
    @Publico("CU-02: valida sesión y titularidad antes de modificar la fecha del documento propio")
    public ResponseEntity<Void> actualizarFechaExpiracionDocumento(UUID usuarioId, FechaExpiracionDocumento cuerpo) {
        var actor = sesion.actual();
        titular.exigir(usuarioId, null);
        actualizarFechaExpiracion.ejecutar(usuarioId, cuerpo.getFechaExpiracionDocumento(), actor, reloj.hoy());
        return ResponseEntity.noContent().build();
    }

    /**
     * CU-02 diferido: quien abrio la cuenta sin documento lo envia cuando quiere operar con
     * dinero. Exige la sesion del titular (el mismo 403 para cualquier otra persona) antes de
     * tocar nada; la aprobacion sigue en manos de la revision humana.
     */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<EstadoDeVerificacion> iniciarVerificacion(UUID usuarioId, Documento cuerpo) {
        // Solo la propia: el token de alta no alcanza y el UUID de la ruta no autoriza nada.
        titular.exigir(usuarioId, null);
        Traza.marcarCasoDeUso("CU-02", usuarioId.toString());
        var documento = MapeoDelAlta.documentoDe(cuerpo, pimienta, huellas);
        UUID verificacionId = iniciarVerificacion.ejecutar(
                usuarioId, documento, MapeoDelAlta.numeroCifradoDe(documento), Traza.actual());
        return ResponseEntity.accepted()
                .body(new EstadoDeVerificacion()
                        .verificacionId(verificacionId)
                        .estado(EstadoDeVerificacion.EstadoEnum.EN_REVISION));
    }

    /** Donde esta el pedido del nivel mas alto. Solo el propio. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<NivelCompletoDeVerificacion> consultarNivelCompleto(UUID usuarioId) {
        titular.exigir(usuarioId, null);
        Traza.marcarCasoDeUso("CU-02", usuarioId.toString());
        return ResponseEntity.ok(aSalida(nivelCompleto.consultar(usuarioId, ip(), Traza.actual())));
    }

    /** Pedirlo abre una verificacion que decide una persona de Cumplimiento. Solo el propio. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<NivelCompletoDeVerificacion> pedirNivelCompleto(UUID usuarioId) {
        titular.exigir(usuarioId, null);
        Traza.marcarCasoDeUso("CU-02", usuarioId.toString());
        return ResponseEntity.ok(aSalida(nivelCompleto.pedir(usuarioId, Traza.actual())));
    }

    private static NivelCompletoDeVerificacion aSalida(NivelCompleto n) {
        var salida = new NivelCompletoDeVerificacion()
                .situacion(NivelCompletoDeVerificacion.SituacionEnum.fromValue(
                        n.situacion().name()))
                .verificacionId(n.verificacionId())
                .motivoRechazo(n.motivoRechazo());
        n.fotos().forEach(f -> salida.addFotosItem(CaraDelExpediente.fromValue(f)));
        return salida;
    }

    /**
     * Si el nombre y el documento declarados son los del titular: SOLO contesta si o no, jamas el dato.
     *
     * <p>Dos puertas. {@code DATOS_SENSIBLES_LEER} es de quien lee documentos de clientes (backoffice) y NO de un
     * participante. La otra es la credencial de SERVICIO de {@code entregas} ({@code SERVICIO_ENTREGAS}).
     */
    @Override
    @Permiso("DATOS_SENSIBLES_LEER")
    @PermisoAlternativo("SERVICIO_ENTREGAS")
    public ResponseEntity<SalidaTitularidad> verificarTitularidad(
            UUID usuarioId, EntradaTitularidad cuerpo, String tokenDelOperador) {
        Traza.marcarCasoDeUso("CU-01", usuarioId.toString());
        limiteDeTitularidad.registrar(sesion.actual().usuarioId());
        var respuesta = new SalidaTitularidad();
        // AMB-F15: el token de la persona que reenvia entregas sigue hasta identidad (rastro como lectura propia).
        respuesta.setCoincide(titularidad.coincide(
                usuarioId, cuerpo.getNombreCompleto(), cuerpo.getDocumento(), ip(), sesion.actual(), tokenDelOperador));
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Publico("CU-01: guardar borrador de avance del alta")
    public ResponseEntity<BorradorOnboarding> guardarBorradorOnboarding(
            UUID verificacionId, BorradorOnboarding cuerpo) {
        Traza.marcarCasoDeUso("CU-01", "guardar-borrador");
        var guardado = guardarBorrador.ejecutar(verificacionId, MapeoDelBorrador.aDominio(cuerpo), Traza.actual());
        return ResponseEntity.ok(MapeoDelBorrador.aModelo(guardado));
    }

    /** Desde donde se lee: va a la bitacora de lectura (regla 90.2.7), nunca al log. Patron de entregas. */
    private static String ip() {
        return ((org.springframework.web.context.request.ServletRequestAttributes)
                        org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getRemoteAddr();
    }
}
