package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.aplicacion.CU82ProcesarRespuesta;
import bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria;
import bo.aportaya.notificaciones.aplicacion.ConsultarMensajeria;
import bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores;
import bo.aportaya.notificaciones.aplicacion.ConsultarSupresion;
import bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria;
import bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos;
import bo.aportaya.notificaciones.aplicacion.GestionarCanalPush;
import bo.aportaya.notificaciones.aplicacion.GobernarProveedores;
import bo.aportaya.notificaciones.aplicacion.RevisarPlantillas;
import bo.aportaya.notificaciones.aplicacion.SolicitarAviso;
import bo.aportaya.notificaciones.web.generado.modelo.AvisoInterno;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaAvisoInterno;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaCanalPush;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaConsultaSupresion;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaNotificacion;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaRespuesta;
import bo.aportaya.notificaciones.web.generado.modelo.EventoDeEntregaRecibido;
import bo.aportaya.notificaciones.web.generado.modelo.PaginaDeAvisosInternos;
import bo.aportaya.notificaciones.web.generado.modelo.PaginaDeEnvios;
import bo.aportaya.notificaciones.web.generado.modelo.PaginaDePlantillas;
import bo.aportaya.notificaciones.web.generado.modelo.ProveedorDeMensajeriaResumen;
import bo.aportaya.notificaciones.web.generado.modelo.SalidaCanalPush;
import bo.aportaya.notificaciones.web.generado.modelo.SalidaMarcarTodosLeidos;
import bo.aportaya.notificaciones.web.generado.modelo.SalidaNotificacion;
import bo.aportaya.notificaciones.web.generado.modelo.SalidaRespuesta;
import bo.aportaya.notificaciones.web.generado.modelo.Supresion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /notificaciones}.
 *
 * <p>El webhook es **la unica puerta que abre alguien de afuera** de todo el sistema
 * que no es una ruta publica de consulta. Va sin sesion porque el proveedor no la
 * tiene, y lo que lo protege es la firma, que CU-82 verifica antes de tocar la base.
 */
@RestController
public class NotificacionesController extends PlantillasYProveedoresController {

    /**
     * El identificador del proceso que atiende los webhooks.
     *
     * <p>Fijo y no aleatorio por peticion: es lo que permite mirar la bitacora y ver
     * todo lo que entro por esta puerta, que es la unica abierta desde afuera.
     */
    private static final UUID PROCESO_DEL_WEBHOOK = UUID.fromString("00000000-0000-0000-0000-0000000082cb");

    private final SolicitarAviso avisos;
    private final ConsultarSupresion supresiones;
    private final CU82ProcesarRespuesta cu82;
    private final ConsultarMensajeria mensajeria;
    private final GestionarAvisosInternos avisosInternos;
    private final GestionarCanalPush canalPush;
    private final SesionDeLaPeticion sesion;
    private final LimiteDeConsultas limiteDeConsultas;

    public NotificacionesController(
            SolicitarAviso avisos,
            ConsultarSupresion supresiones,
            CU82ProcesarRespuesta cu82,
            ConsultarMensajeria mensajeria,
            GestionarAvisosInternos avisosInternos,
            GestionarCanalPush canalPush,
            RevisarPlantillas revision,
            ConsultarEstadoDeLaMensajeria estado,
            DarDeAltaProveedorDeMensajeria alta,
            ConsultarOperacionDeProveedores operacion,
            GobernarProveedores gobierno,
            SesionDeLaPeticion sesion,
            Reloj reloj,
            @Value("${aportaya.supresion.consultas-por-minuto:30}") int consultasPorMinuto) {
        super(revision, estado, alta, operacion, gobierno, sesion);
        this.avisos = avisos;
        this.supresiones = supresiones;
        this.cu82 = cu82;
        this.mensajeria = mensajeria;
        this.avisosInternos = avisosInternos;
        this.canalPush = canalPush;
        this.sesion = sesion;
        this.limiteDeConsultas = new LimiteDeConsultas(reloj, consultasPorMinuto, Duration.ofMinutes(1));
    }

    /**
     * Si un destino pidio no recibir mas, con el contacto en el cuerpo (90.2.2) y con tope por actor: es un oraculo
     * de «este contacto pidio no recibir» y sin tope recorre una agenda. La pregunta CU-69 de {@code grupos} antes de
     * invitar. El GET con el contacto en la query se retiro (F1.L5.M27).
     */
    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<Supresion> verificarSupresion(EntradaConsultaSupresion cuerpo) {
        return preguntar(cuerpo.getIdentificador(), cuerpo.getCategoria());
    }

    private ResponseEntity<Supresion> preguntar(String identificador, String categoria) {
        Traza.marcarCasoDeUso("CU-80", categoria);

        var contexto = sesion.actual();
        limiteDeConsultas.registrar(contexto.usuarioId());
        var respuesta = new Supresion();
        respuesta.setSuprimido(supresiones.estaSuprimido(identificador, categoria, contexto));
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("SOPORTE")
    public ResponseEntity<SalidaNotificacion> emitirNotificacion(UUID idempotencyKey, EntradaNotificacion cuerpo) {
        Traza.marcarCasoDeUso("CU-80", cuerpo.getEvento());

        // El contrato dice `datos: object`, pero el generador lo tipa como Object y una cadena o una lista
        // pasan la validacion: se cierra aca (96.2.1) en vez de publicar en el outbox algo que ninguna plantilla sabe
        // leer.
        if (!(cuerpo.getDatos() instanceof java.util.Map<?, ?>)) {
            throw new bo.aportaya.plataforma.dominio.ErrorDeDominio("Los datos del aviso tienen que ser un objeto.");
        }

        var salida = avisos.ejecutar(
                new SolicitarAviso.Entrada(cuerpo.getDestinatarioId(), cuerpo.getEvento(), cuerpo.getDatos()),
                sesion.actual());

        var respuesta = new SalidaNotificacion();
        respuesta.setNotificacionId(salida.notificacionId());
        respuesta.setCanales(salida.canales().stream()
                .map(SalidaNotificacion.CanalesEnum::fromValue)
                .toList());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(respuesta);
    }

    @Override
    @Publico("CU-82: el proveedor que entrega el mensaje no tiene sesion; lo autentica su firma")
    public ResponseEntity<SalidaRespuesta> procesarRespuestaEntrante(String proveedor, EntradaRespuesta cuerpo) {
        Traza.marcarCasoDeUso("CU-82", proveedor);

        var salida = cu82.ejecutar(
                new CU82ProcesarRespuesta.EntradaRespuesta(
                        // F1.L5.M23: lo de afuera de la carga es deprecado y solo se compara con lo firmado; la ruta
                        // no esta firmada y ya no aporta el canal.
                        MapeoDelWebhook.canal(cuerpo),
                        MapeoDelWebhook.remitente(cuerpo),
                        cuerpo.getFirma(),
                        cuerpo.getCargaUtil(),
                        MapeoDelWebhook.contenido(cuerpo),
                        MapeoDelWebhook.clave(cuerpo),
                        MapeoDelWebhook.relacionada(cuerpo)),
                // Sin sesion de usuario: el proveedor no la tiene. `deSistema` no es
                // una excepcion a las politicas de fila, es un rol con las suyas.
                ContextoSesion.deSistema(
                        PROCESO_DEL_WEBHOOK, new bo.aportaya.plataforma.dominio.Traza(Traza.actual())));

        var respuesta = new SalidaRespuesta();
        respuesta.setRespuestaId(salida.respuestaId());
        respuesta.setIntencion(SalidaRespuesta.IntencionEnum.fromValue(salida.intencion()));
        respuesta.setAccion(SalidaRespuesta.AccionEnum.fromValue(salida.accion()));
        respuesta.setReferenciaId(salida.referenciaId());
        return ResponseEntity.ok(respuesta);
    }

    // Auditoria operativa de la mensajeria (backoffice carril A · A6): lee, no escribe, y no ve a quien
    // se le escribio. No hay permiso de mensajeria sembrado; AUDITORIA_LEER es el unico que aplica.
    @Override
    @Permiso("AUDITORIA_LEER")
    public ResponseEntity<PaginaDePlantillas> listarPlantillas(
            List<String> estados, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-80", "plantillas");
        var pagina = mensajeria.plantillas(
                estados, Optional.ofNullable(antesDe), Optional.ofNullable(antesDeId), limite, sesion.actual());
        return ResponseEntity.ok(MapeoDeMensajeria.plantillas(pagina));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    public ResponseEntity<PaginaDeEnvios> listarEnvios(
            List<String> estados, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-83", "envios");
        var pagina = mensajeria.envios(
                estados, Optional.ofNullable(antesDe), Optional.ofNullable(antesDeId), limite, sesion.actual());
        return ResponseEntity.ok(MapeoDeMensajeria.envios(pagina));
    }

    /** Sistemas › Proveedores: los proveedores de mensajeria. */
    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<List<ProveedorDeMensajeriaResumen>> listarProveedoresDeMensajeria() {
        Traza.marcarCasoDeUso("TABLERO-SISTEMAS", "notificaciones/proveedores");
        return ResponseEntity.ok(mensajeria.proveedores(sesion.actual()).stream()
                .map(MapeoDePlantillas::proveedor)
                .toList());
    }

    /** Sistemas › Webhooks: los ultimos avisos de entrega de los proveedores. */
    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<List<EventoDeEntregaRecibido>> listarEventosDeEntregaRecibidos(Integer limite) {
        Traza.marcarCasoDeUso("TABLERO-SISTEMAS", "notificaciones/webhooks-recibidos");
        return ResponseEntity.ok(mensajeria.eventosDeEntrega(limite == null ? 50 : limite, sesion.actual()).stream()
                .map(e -> {
                    var salida = new EventoDeEntregaRecibido(
                            e.id(),
                            e.proveedorCodigo(),
                            e.canal(),
                            EventoDeEntregaRecibido.TipoEventoEnum.fromValue(e.tipoEvento()),
                            e.recibidoEn(),
                            e.fechaHoraProveedor());
                    e.codigoError().ifPresent(salida::setCodigoError);
                    return salida;
                })
                .toList());
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"ADMIN_PLATAFORMA"})
    public ResponseEntity<PaginaDeAvisosInternos> consultarAvisosInternos(Boolean soloNoLeidos, Integer limite) {
        Traza.marcarCasoDeUso("CU-80", "avisos-internos");
        var contexto = sesion.actual();
        Set<String> roles = new HashSet<>(sesion.permisos());
        if (contexto.rol() != null) {
            roles.add(contexto.rol());
        }
        boolean noLeidos = Boolean.TRUE.equals(soloNoLeidos);
        int lim = limite != null ? limite : 20;
        var pagina = avisosInternos.consultar(contexto.usuarioId(), roles, noLeidos, lim, contexto);
        return ResponseEntity.ok(pagina);
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    @PermisoAlternativo({"ALARMA_EMITIR"})
    public ResponseEntity<AvisoInterno> emitirAvisoInterno(EntradaAvisoInterno entrada, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-80", "emitir-aviso-interno");
        var ctx = sesion.actual();
        // E6: quien solo trae ALARMA_EMITIR (el evaluador) deja alertas para un rol, y nada mas. Sin esto, su
        // credencial
        // robada serviria para mandarle a una persona un aviso cualquiera con un enlace.
        boolean administra =
                "ADMIN_PLATAFORMA".equals(ctx.rol()) || sesion.permisos().contains("ADMIN_PLATAFORMA");
        if (!administra
                && (entrada.getTipo() != EntradaAvisoInterno.TipoEnum.ALERTA
                        || entrada.getUsuarioId() != null
                        || entrada.getRolDestinatario() == null
                        || (entrada.getEnlace() != null && !entrada.getEnlace().matches("/[a-z][a-z0-9/-]*")))) {
            throw new AccessDeniedException("ALARMA_EMITIR solo deja alertas para un rol");
        }
        var creado = avisosInternos.emitir(entrada, idempotencyKey, ctx);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"ADMIN_PLATAFORMA"})
    public ResponseEntity<AvisoInterno> marcarAvisoLeido(UUID id) {
        Traza.marcarCasoDeUso("CU-80", "marcar-aviso-leido");
        var contexto = sesion.actual();
        Set<String> roles = new HashSet<>(sesion.permisos());
        if (contexto.rol() != null) {
            roles.add(contexto.rol());
        }
        return avisosInternos
                .marcarLeido(id, roles, contexto)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"ADMIN_PLATAFORMA"})
    public ResponseEntity<SalidaMarcarTodosLeidos> marcarTodosAvisosLeidos() {
        Traza.marcarCasoDeUso("CU-80", "marcar-todos-avisos-leidos");
        var contexto = sesion.actual();
        Set<String> roles = new HashSet<>(sesion.permisos());
        if (contexto.rol() != null) {
            roles.add(contexto.rol());
        }
        var salida = avisosInternos.marcarTodosLeidos(contexto.usuarioId(), roles, contexto);
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaCanalPush> registrarCanalPush(EntradaCanalPush cuerpo) {
        var registrado =
                canalPush.registrar(cuerpo.getToken(), cuerpo.getPlataforma().getValue(), sesion.actual());
        return ResponseEntity.ok(new SalidaCanalPush()
                .id(registrado.id())
                .plataforma(SalidaCanalPush.PlataformaEnum.fromValue(registrado.plataforma()))
                .estado(SalidaCanalPush.EstadoEnum.ACTIVO));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> darDeBajaCanalPush() {
        canalPush.darDeBaja(sesion.actual());
        return ResponseEntity.noContent().build();
    }
}
