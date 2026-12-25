package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU99ActivarProveedor;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.aportes.web.generado.PagosApi;
import bo.aportaya.aportes.web.generado.modelo.EntradaDisputa;
import bo.aportaya.aportes.web.generado.modelo.EntradaEnrutamiento;
import bo.aportaya.aportes.web.generado.modelo.EntradaProveedor;
import bo.aportaya.aportes.web.generado.modelo.EntradaRechazo;
import bo.aportaya.aportes.web.generado.modelo.EntradaReembolso;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeProveedoresPorActivar;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeReembolsosPendientes;
import bo.aportaya.aportes.web.generado.modelo.ProveedorDePagoResumen;
import bo.aportaya.aportes.web.generado.modelo.SalidaDisputa;
import bo.aportaya.aportes.web.generado.modelo.SalidaEjecucionReembolso;
import bo.aportaya.aportes.web.generado.modelo.SalidaEnrutamiento;
import bo.aportaya.aportes.web.generado.modelo.SalidaProveedor;
import bo.aportaya.aportes.web.generado.modelo.SalidaReembolso;
import bo.aportaya.aportes.web.generado.modelo.SalidaWebhook;
import bo.aportaya.aportes.web.generado.modelo.WebhookRecibido;
import bo.aportaya.plataforma.web.CursorDePagina;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Las paginas de {@code /pagos}: reembolsos, disputas, enrutado de proveedores y el webhook. */
@RestController
public class PagosController implements PagosApi {

    private final CU19ReembolsarPago cu19;
    private final CU99EnrutarProveedor cu99;
    private final CU99ActivarProveedor activacion;
    private final CU100RecibirWebhookPasarela cu100;
    private final ConsultarPlataformaDePagos plataforma;
    private final SesionDeLaPeticion sesion;

    public PagosController(
            CU19ReembolsarPago cu19,
            CU99EnrutarProveedor cu99,
            CU99ActivarProveedor activacion,
            CU100RecibirWebhookPasarela cu100,
            ConsultarPlataformaDePagos plataforma,
            SesionDeLaPeticion sesion) {
        this.cu19 = cu19;
        this.cu99 = cu99;
        this.activacion = activacion;
        this.cu100 = cu100;
        this.plataforma = plataforma;
        this.sesion = sesion;
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaReembolso> solicitarReembolso(
            UUID idempotencyKey, UUID pagoId, EntradaReembolso cuerpo) {
        Traza.marcarCasoDeUso("CU-19", pagoId.toString());
        // F1.L1.M07 (BOLA): el pago de otro es 404, sin crear la solicitud ni emitir el evento.
        if (!cu19.esPagoDelSolicitante(pagoId, sesion.actual())) {
            return ResponseEntity.notFound().build();
        }

        var salida = cu19.solicitar(
                new CU19ReembolsarPago.EntradaReembolso(
                        pagoId,
                        MapeoDeAportes.dinero(cuerpo.getMonto()),
                        cuerpo.getMotivo().getValue(),
                        // F1.L1.M09: antes la clave llegaba y se descartaba.
                        idempotencyKey.toString()),
                sesion.actual());

        var respuesta = new SalidaReembolso();
        respuesta.setReembolsoId(salida.reembolsoId());
        respuesta.setEstado(SalidaReembolso.EstadoEnum.fromValue(salida.estado()));
        respuesta.setDisponibleRestante(MapeoDeAportes.dinero(salida.disponibleRestante()));
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<SalidaEjecucionReembolso> aprobarReembolso(UUID idempotencyKey, UUID reembolsoId) {
        Traza.marcarCasoDeUso("CU-19", reembolsoId.toString());

        var salida = cu19.aprobar(reembolsoId, sesion.actual());

        var respuesta = new SalidaEjecucionReembolso();
        respuesta.setReembolsoId(salida.reembolsoId());
        respuesta.setEstado(SalidaEjecucionReembolso.EstadoEnum.fromValue(salida.estado()));
        respuesta.setObligacionId(salida.obligacionId());
        respuesta.setEstadoObligacion(salida.estadoObligacion());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("DISPUTA_GESTIONAR")
    public ResponseEntity<SalidaDisputa> registrarDisputa(UUID pagoId, EntradaDisputa cuerpo) {
        Traza.marcarCasoDeUso("CU-19", pagoId.toString());

        var salida = cu19.registrarDisputa(
                new CU19ReembolsarPago.EntradaDisputa(
                        pagoId,
                        cuerpo.getTipo().getValue(),
                        cuerpo.getDescripcion(),
                        MapeoDeAportes.dinero(cuerpo.getMontoDisputado()),
                        cuerpo.getReferenciaDelProveedor()),
                sesion.actual());

        var respuesta = new SalidaDisputa();
        respuesta.setDisputaId(salida.disputaId());
        respuesta.setFechaLimiteRespuesta(salida.fechaLimiteRespuesta());
        respuesta.setEsNueva(salida.esNueva());
        var estado = salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    @Override
    @Permiso("PROVEEDOR_PAGO_REGISTRAR")
    public ResponseEntity<SalidaProveedor> darDeAltaProveedor(UUID idempotencyKey, EntradaProveedor cuerpo) {
        Traza.marcarCasoDeUso("CU-99", cuerpo.getCodigo());

        var salida = cu99.darDeAlta(
                new CU99EnrutarProveedor.EntradaAlta(
                        cuerpo.getCodigo(),
                        cuerpo.getNombre(),
                        cuerpo.getTipo().getValue(),
                        cuerpo.getUrlBase().toString(),
                        cuerpo.getReferenciaCredenciales(),
                        new BigDecimal(cuerpo.getComisionFija()),
                        new BigDecimal(cuerpo.getComisionPorcentual()),
                        Boolean.TRUE.equals(cuerpo.getSoportaWebhook()),
                        Boolean.TRUE.equals(cuerpo.getSoportaConsultaEstado()),
                        cuerpo.getPrioridad(),
                        Boolean.TRUE.equals(cuerpo.getTieneContratoVigente()),
                        Boolean.TRUE.equals(cuerpo.getPruebasCompletas()),
                        // F1.L1.M09: antes la clave llegaba y se descartaba.
                        idempotencyKey.toString(),
                        cuerpo.getMotivo()),
                sesion.actual());

        return ResponseEntity.status(HttpStatus.CREATED).body(proveedor(salida));
    }

    @Override
    @Permiso("PROVEEDOR_PAGO_ACTIVAR")
    public ResponseEntity<SalidaProveedor> activarProveedorDePago(UUID idempotencyKey, UUID proveedorId) {
        Traza.marcarCasoDeUso("CU-99", proveedorId.toString());
        return ResponseEntity.ok(proveedor(activacion.activar(proveedorId, sesion.actual())));
    }

    @Override
    @Permiso("PROVEEDOR_PAGO_ACTIVAR")
    public ResponseEntity<SalidaProveedor> rechazarProveedorDePago(
            UUID idempotencyKey, UUID proveedorId, EntradaRechazo cuerpo) {
        Traza.marcarCasoDeUso("CU-99", proveedorId.toString());
        return ResponseEntity.ok(proveedor(activacion.rechazar(proveedorId, cuerpo.getMotivo(), sesion.actual())));
    }

    @Override
    @Permiso("PROVEEDOR_PAGO_ACTIVAR")
    public ResponseEntity<PaginaDeProveedoresPorActivar> listarProveedoresPorActivar(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        var cursor = new CursorDePagina(despuesDe, despuesDeId);
        var ctx = sesion.actual();
        var filas = activacion.pendientes(cursor.fecha(), cursor.id(), limite + 1, ctx);
        return ResponseEntity.ok(MapeoDeProveedoresPorActivar.pagina(filas, limite, ctx.usuarioId()));
    }

    private static SalidaProveedor proveedor(CU99EnrutarProveedor.SalidaAlta salida) {
        var respuesta = new SalidaProveedor();
        respuesta.setProveedorId(salida.proveedorId());
        respuesta.setCodigo(salida.codigo());
        respuesta.setActivo(salida.activo());
        return respuesta;
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaEnrutamiento> enrutarCobro(EntradaEnrutamiento cuerpo) {
        Traza.marcarCasoDeUso("CU-99", cuerpo.getClaveIdempotencia());

        var salida = cu99.enrutar(
                new CU99EnrutarProveedor.EntradaEnrutamiento(
                        cuerpo.getClaveIdempotencia(), cuerpo.getYaIntentados(), cuerpo.getSaludObservada()),
                sesion.actual());

        var respuesta = new SalidaEnrutamiento();
        respuesta.setProveedorId(salida.proveedorId());
        respuesta.setProveedorCodigo(salida.proveedorCodigo());
        respuesta.setClaveIdempotencia(salida.claveIdempotencia());
        respuesta.setEstadoAnteTimeout(SalidaEnrutamiento.EstadoAnteTimeoutEnum.fromValue(salida.estadoAnteTimeout()));
        respuesta.setPuedeConsultarEstado(salida.puedeConsultarEstado());
        return ResponseEntity.ok(respuesta);
    }

    /**
     * CU-100 · el webhook de la pasarela (Q-02, DECIDIDA 2026-09-21).
     *
     * <p>Publica a proposito: la pasarela no tiene una sesion nuestra. La firma
     * HMAC-SHA256 y la ventana temporal son la autenticacion, y el caso de uso las
     * verifica ANTES de leer una sola linea del cuerpo. Firma invalida, ventana
     * vencida o proveedor sin soporte: {@code 401} generico, sin escribir nada.
     */
    @Override
    @Publico("CU-100: la pasarela no tiene JWT nuestro; se autentica con HMAC-SHA256 + ventana (Q-02)")
    public ResponseEntity<SalidaWebhook> recibirWebhookPasarela(
            String proveedorCodigo, String xFirma, String xTimestamp, String body) {
        var resultado =
                cu100.recibir(new CU100RecibirWebhookPasarela.Entrada(proveedorCodigo, body, xFirma, xTimestamp));

        if (resultado.estado() == CU100RecibirWebhookPasarela.Resultado.Estado.FIRMA_INVALIDA) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        var respuesta = new SalidaWebhook();
        respuesta.setWebhookId(resultado.webhookId());
        respuesta.setPagoId(resultado.pagoId());
        respuesta.setMotivo(resultado.motivo());
        respuesta.setEstado(
                SalidaWebhook.EstadoEnum.fromValue(resultado.estado().name()));
        return ResponseEntity.ok(respuesta);
    }

    /** Sistemas › Proveedores: los proveedores de pago, sin credenciales. */
    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<List<ProveedorDePagoResumen>> listarProveedoresDePago() {
        Traza.marcarCasoDeUso("TABLERO-SISTEMAS", "pagos/proveedores");
        return ResponseEntity.ok(plataforma.proveedores(sesion.actual()).stream()
                .map(p -> new ProveedorDePagoResumen(
                        p.id(),
                        p.codigo(),
                        p.nombre(),
                        ProveedorDePagoResumen.TipoEnum.fromValue(p.tipo()),
                        p.activo(),
                        p.soportaWebhook(),
                        p.prioridad()))
                .toList());
    }

    /** Sistemas › Webhooks: los ultimos recibidos, sin payload ni firma. */
    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<List<WebhookRecibido>> listarWebhooksRecibidos(Integer limite) {
        Traza.marcarCasoDeUso("TABLERO-SISTEMAS", "pagos/webhooks-recibidos");
        return ResponseEntity.ok(plataforma.webhooks(limite == null ? 50 : limite, sesion.actual()).stream()
                .map(w -> {
                    var salida = new WebhookRecibido(
                            w.id(),
                            w.proveedorCodigo(),
                            w.evento(),
                            WebhookRecibido.EstadoEnum.fromValue(w.estado()),
                            w.firmaValida(),
                            w.recibidoEn(),
                            w.intentos());
                    w.procesadoEn().ifPresent(salida::setProcesadoEn);
                    return salida;
                })
                .toList());
    }

    private ObjectProvider<ReembolsosPendientes> pendientes;

    /** Por setter: el constructor no cambia. */
    @Autowired
    void conPendientes(ObjectProvider<ReembolsosPendientes> pendientes) {
        this.pendientes = pendientes;
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<PaginaDeReembolsosPendientes> listarReembolsosPendientes(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-19", "pendientes");
        // Un cursor a medias es entrada mal formada (400 AP-VAL-02), no una regla del caso de uso.
        if ((despuesDe == null) != (despuesDeId == null)) {
            throw new jakarta.validation.ConstraintViolationException("cursor a medias", java.util.Set.of());
        }
        return ResponseEntity.ok(MapeoDeReembolsosPendientes.pagina(
                pendientes.getObject().listar(despuesDe, despuesDeId, limite, sesion.actual())));
    }
}
