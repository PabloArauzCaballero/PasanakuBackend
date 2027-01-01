package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor;
import bo.aportaya.entregas.aplicacion.ConsultarDesembolsos;
import bo.aportaya.entregas.web.generado.DesembolsosApi;
import bo.aportaya.entregas.web.generado.modelo.DesembolsoEnLista;
import bo.aportaya.entregas.web.generado.modelo.EntradaAnulacionDesembolso;
import bo.aportaya.entregas.web.generado.modelo.EntradaOrdenDesembolso;
import bo.aportaya.entregas.web.generado.modelo.EntradaRespuestaDesembolso;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeDesembolsos;
import bo.aportaya.entregas.web.generado.modelo.SalidaAnulacionDesembolso;
import bo.aportaya.entregas.web.generado.modelo.SalidaAvisoDeDesembolso;
import bo.aportaya.entregas.web.generado.modelo.SalidaIntentoDesembolso;
import bo.aportaya.entregas.web.generado.modelo.SalidaOrdenDesembolso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /desembolsos}: la orden y la respuesta del proveedor.
 *
 * <p>La respuesta se anota como un intento mas y nunca sobreescribe al anterior: lo que
 * un proveedor contesto —y cuando— es lo unico que permite reclamarle despues.
 */
@RestController
public class DesembolsosController implements DesembolsosApi {

    private final ConsultarDesembolsos consultas;
    private final SesionDeLaPeticion sesion;
    private final bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas firmas;
    private final CU28AnularOrden anulacion;
    // R-DES-11 · la pide ENTREGA_EJECUTAR y la aprueba otra persona con ENTREGA_AUTORIZAR (como la retoma, condicion
    // 181).
    private final bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada reenvio;
    // F3.S2.M2 · existe solo con `aportaya.proveedor-desembolso.habilitado`=true (D30); sin el, la ruta responde 404.
    private org.springframework.beans.factory.ObjectProvider<CU28RecibirAvisoDelProveedor> avisos;

    public DesembolsosController(
            CU28AnularOrden anulacion,
            ConsultarDesembolsos consultas,
            SesionDeLaPeticion sesion,
            bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas firmas,
            bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada reenvio) {
        this.reenvio = reenvio;
        this.anulacion = anulacion;
        this.consultas = consultas;
        this.sesion = sesion;
        this.firmas = firmas;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void conAvisos(org.springframework.beans.factory.ObjectProvider<CU28RecibirAvisoDelProveedor> avisos) {
        this.avisos = avisos;
    }

    /**
     * F3.S2.M2 · el aviso firmado del proveedor. Publico a proposito: se autentica con HMAC + ventana, verificados por
     * el caso de uso antes de leer el cuerpo. Firma invalida o fuera de ventana: 401 sin escribir nada.
     */
    @Override
    @Publico(
            "CU-28: el proveedor de desembolso no tiene JWT nuestro; se autentica con HMAC-SHA256 + ventana de +-5 min")
    public ResponseEntity<SalidaAvisoDeDesembolso> recibirAvisoDelProveedorDeDesembolso(
            String proveedor, String xFirma, String xTimestamp, String body) {
        var caso = avisos == null ? null : avisos.getIfAvailable();
        if (caso == null) {
            return ResponseEntity.notFound().build();
        }
        var salida = caso.recibir(new CU28RecibirAvisoDelProveedor.Entrada(xTimestamp, body, xFirma));
        if (salida.resultado() == CU28RecibirAvisoDelProveedor.Resultado.FIRMA_INVALIDA) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var respuesta = new SalidaAvisoDeDesembolso();
        respuesta.setResultado(SalidaAvisoDeDesembolso.ResultadoEnum.fromValue(
                salida.resultado().name()));
        respuesta.setEstadoDeLaOrden(salida.estadoDeLaOrden());
        return salida.resultado() == CU28RecibirAvisoDelProveedor.Resultado.PROCESADO
                ? ResponseEntity.ok(respuesta)
                : ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(respuesta);
    }

    // R10-16 · el estado honesto de las firmas para el portal: cifras y fechas, sin datos de personas.
    @Override
    @Permiso("ENTREGA_AUTORIZAR")
    @PermisoAlternativo({"ENTREGA_EJECUTAR", "AUDITORIA_LEER"})
    public ResponseEntity<bo.aportaya.entregas.web.generado.modelo.EstadoDeLasFirmas> consultarEstadoDeLasFirmas() {
        Traza.marcarCasoDeUso("CU-28", "estado-de-las-firmas");
        var e = firmas.ver(sesion.actual());
        var salida = new bo.aportaya.entregas.web.generado.modelo.EstadoDeLasFirmas();
        salida.setStepUpExigidoDesde(e.stepUpExigidoDesde());
        salida.setConvivenciaVigente(e.convivenciaVigente());
        salida.setEvidenciaExigida(
                bo.aportaya.entregas.web.generado.modelo.EstadoDeLasFirmas.EvidenciaExigidaEnum.fromValue(
                        e.evidenciaExigida()));
        salida.setEntregasSinTitularConfirmado(e.entregasSinTitularConfirmado());
        salida.setVerificadorDeCuentas(e.verificadorDeCuentas());
        return ResponseEntity.ok(salida);
    }

    // Tesoreria la opera (ENTREGA_EJECUTAR) y Auditoria la lee: ninguno de los dos mueve plata desde aca.
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<PaginaDeDesembolsos> listarDesembolsos(
            List<String> estados, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-28", "bandeja");
        var pagina = consultas.listar(
                estados, Optional.ofNullable(antesDe), Optional.ofNullable(antesDeId), limite, sesion.actual());
        var salida = new PaginaDeDesembolsos();
        salida.setItems(pagina.items().stream()
                .map(d -> {
                    var r = new DesembolsoEnLista();
                    r.setOrdenId(d.ordenId());
                    r.setEntregaId(d.entregaId());
                    r.setProveedorId(d.proveedorId());
                    r.setMonto(MapeoDeEntregas.dinero(d.monto()));
                    r.setEstado(DesembolsoEnLista.EstadoEnum.fromValue(d.estado()));
                    r.setIntentos(d.intentos());
                    r.setUltimoResultado(d.ultimoResultado()
                            .map(DesembolsoEnLista.UltimoResultadoEnum::fromValue)
                            .orElse(null));
                    r.setUltimoCodigoError(d.ultimoCodigoError().orElse(null));
                    r.setReintentableEn(d.reintentableEn().orElse(null));
                    r.setCreadaEn(d.creadaEn());
                    r.setAcreditadaEn(d.acreditadaEn().orElse(null));
                    r.setReenvio(d.reenvio()
                            .map(DesembolsoEnLista.ReenvioEnum::fromValue)
                            .orElse(null));
                    return r;
                })
                .toList());
        salida.setProximoAntesDe(pagina.proximoAntesDe().orElse(null));
        salida.setProximoAntesDeId(pagina.proximoAntesDeId().orElse(null));
        return ResponseEntity.ok(salida);
    }

    /**
     * H3.S2.M1 (supuesto a confirmar con Pablo): la orden de desembolso ya no la emite una persona. Tras el fondeo la
     * emite el sistema ({@code EntregaAutomatica}) contra la cuenta verificada del beneficiario, con el recaudo vuelto a
     * preguntar y una sola orden viva. Responde 410 sin efecto (contrato 4.2.0); la acreditacion sigue siendo del aviso
     * firmado del proveedor.
     */
    @Deprecated
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaOrdenDesembolso> emitirOrdenDesembolso(
            UUID idempotencyKey, EntradaOrdenDesembolso cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(28, 25),
                "La orden de desembolso ya no se emite a mano: la emite el sistema cuando el pozo esta fondeado.");
    }

    /** R10-18 / R10-23 · anular una RETENIDA: operador, ENTREGA_EJECUTAR, step-up, cuatro ojos y, si llego al proveedor, su confirmacion. */
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaAnulacionDesembolso> anularOrdenDesembolso(
            UUID ordenId, EntradaAnulacionDesembolso cuerpo) {
        Traza.marcarCasoDeUso("CU-28", ordenId.toString());
        var salida = anulacion.anular(ordenId, cuerpo.getMotivo(), cuerpo.getEvidenciaMfa(), sesion.actual());
        var respuesta = new SalidaAnulacionDesembolso();
        respuesta.setOrdenId(salida.ordenId());
        respuesta.setEntregaId(salida.entregaId());
        respuesta.setEstado(SalidaAnulacionDesembolso.EstadoEnum.fromValue(salida.estado()));
        respuesta.setEsNueva(salida.esNueva());
        // R10-23: el proveedor todavia no confirmo la cancelacion; la orden sigue viva.
        var estado = "ANULACION_PENDIENTE".equals(salida.estado()) ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    /**
     * F1.L2.M05 (SEG-005): una persona ya no puede anotar la respuesta del proveedor. Con {@code exitoso=true} marcaba
     * ACREDITADA y publicaba el asiento sin firma de nadie. La unica via es el webhook firmado del proveedor (F3.L2.M02,
     * que reutiliza {@code CU28EmitirDesembolso.anotarRespuesta}); mientras no exista, la orden queda en el proveedor
     * (P-14: no se mueve dinero real). Responde 410 hasta que el backoffice suelte la operacion (regla 98.1.3).
     */
    @Deprecated
    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaIntentoDesembolso> anotarRespuestaDesembolso(
            UUID ordenId, EntradaRespuestaDesembolso cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(28, 8),
                "La respuesta del proveedor ya no se anota a mano: la confirma el proveedor con su aviso firmado.");
    }

    @Override
    @Permiso("ENTREGA_EJECUTAR")
    @PermisoAlternativo({"ENTREGA_AUTORIZAR", "AUDITORIA_LEER"})
    public ResponseEntity<bo.aportaya.entregas.web.generado.modelo.EstadoDelReenvio> consultarReenvioDeEntrega(
            UUID ordenId) {
        Traza.marcarCasoDeUso("CU-28", ordenId.toString());
        return ResponseEntity.ok(MapeoDelReenvio.aSalida(reenvio.consultar(ordenId, ip(), sesion.actual())));
    }

    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<bo.aportaya.entregas.web.generado.modelo.EstadoDelReenvio> pedirReenvioDeEntrega(
            UUID ordenId, bo.aportaya.entregas.web.generado.modelo.EntradaPedidoDeReenvio cuerpo) {
        Traza.marcarCasoDeUso("CU-28", ordenId.toString());
        var constancias = cuerpo.getConstancias().stream()
                .map(c -> new bo.aportaya.entregas.dominio.ReenvioDeEntrega.ConstanciaPedida(
                        c.getOrdenId(), c.getReferencia(), c.getFecha()))
                .toList();
        return ResponseEntity.ok(MapeoDelReenvio.aSalida(reenvio.pedir(ordenId, constancias, ip(), sesion.actual())));
    }

    @Override
    @Permiso("ENTREGA_AUTORIZAR")
    public ResponseEntity<bo.aportaya.entregas.web.generado.modelo.SalidaAprobacionDeReenvio> aprobarReenvioDeEntrega(
            UUID ordenId, bo.aportaya.entregas.web.generado.modelo.EntradaAprobacionDeReenvio cuerpo) {
        Traza.marcarCasoDeUso("CU-28", ordenId.toString());
        var salida = reenvio.aprobar(
                ordenId, cuerpo.getPedidoId(), cuerpo.getCuentaDestinoId(), cuerpo.getEvidenciaMfa(), sesion.actual());
        var respuesta = new bo.aportaya.entregas.web.generado.modelo.SalidaAprobacionDeReenvio();
        respuesta.setOrdenId(salida.ordenId());
        respuesta.setEntregaId(salida.entregaId());
        respuesta.setEstado(salida.estado());
        respuesta.setEsNueva(salida.esNueva());
        return ResponseEntity.status(salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(respuesta);
    }

    /** Desde donde se lee: va al rastro de lectura (regla 90.2.7), nunca al log. */
    private static String ip() {
        return ((org.springframework.web.context.request.ServletRequestAttributes)
                        org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getRemoteAddr();
    }
}
