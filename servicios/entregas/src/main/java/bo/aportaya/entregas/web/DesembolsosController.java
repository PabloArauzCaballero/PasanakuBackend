package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor;
import bo.aportaya.entregas.aplicacion.ConsultarDesembolsos;
import bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta;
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
import org.springframework.beans.factory.ObjectProvider;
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

    private final CU28EmitirDesembolso cu28;
    private final ConsultarDesembolsos consultas;
    private final SesionDeLaPeticion sesion;
    private final MedidaDeCuenta medidaDeCuenta;
    private final bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas firmas;
    private final CU28AnularOrden anulacion;
    private final ObjectProvider<CU28RecibirAvisoDelProveedor> avisos;

    public DesembolsosController(
            CU28EmitirDesembolso cu28,
            CU28AnularOrden anulacion,
            ConsultarDesembolsos consultas,
            SesionDeLaPeticion sesion,
            MedidaDeCuenta medidaDeCuenta,
            bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas firmas,
            ObjectProvider<CU28RecibirAvisoDelProveedor> avisos) {
        this.avisos = avisos;
        this.cu28 = cu28;
        this.anulacion = anulacion;
        this.consultas = consultas;
        this.sesion = sesion;
        this.medidaDeCuenta = medidaDeCuenta;
        this.firmas = firmas;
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
                    return r;
                })
                .toList());
        salida.setProximoAntesDe(pagina.proximoAntesDe().orElse(null));
        salida.setProximoAntesDeId(pagina.proximoAntesDeId().orElse(null));
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<SalidaOrdenDesembolso> emitirOrdenDesembolso(
            UUID idempotencyKey, EntradaOrdenDesembolso cuerpo) {
        Traza.marcarCasoDeUso("CU-28", cuerpo.getEntregaId().toString());

        var ctx = sesion.actual();
        // CU-134 (D-11): se pregunta a identidad FUERA de la transaccion de emitir (invariante 6).
        boolean retenida = cu28.titularDeLaCuenta(cuerpo.getCuentaDestinoId(), ctx)
                .map(medidaDeCuenta::retieneEntrega)
                .orElse(false);
        var salida = cu28.emitir(
                new CU28EmitirDesembolso.EntradaOrden(
                        cuerpo.getEntregaId(),
                        cuerpo.getProveedorId(),
                        cuerpo.getCuentaDestinoId(),
                        cuerpo.getGlosa(),
                        idempotencyKey.toString(),
                        // R2 (EJEC10): la retencion del saldo la decide el caso de uso desde el fondeo del pozo
                        // (regla 90.1.7); el cuerpo ya no la trae (contrato 4.0.0). Este valor es la medida de la
                        // cuenta destino (CU-134), no el saldo.
                        retenida,
                        cuerpo.getEvidenciaMfa()),
                ctx);

        var respuesta = new SalidaOrdenDesembolso();
        respuesta.setOrdenId(salida.ordenId());
        respuesta.setEstado(SalidaOrdenDesembolso.EstadoEnum.fromValue(salida.estado()));
        respuesta.setClaveIdempotencia(salida.claveIdempotencia());
        respuesta.setIntentos(salida.intentos());
        respuesta.setEsNueva(salida.esNueva());

        var estado = salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    /**
     * F3.S2.M2 · el aviso firmado del proveedor de desembolso, la unica via a ACREDITADA.
     *
     * <p>Publica a proposito: el proveedor no tiene una sesion nuestra. La firma HMAC-SHA256 y la ventana temporal son la
     * autenticacion, y el caso de uso las verifica ANTES de leer una linea del cuerpo. Firma invalida, ventana vencida o
     * proveedor de desembolso no habilitado: {@code 401} generico, sin escribir nada.
     */
    @Override
    @Publico("CU-28: el proveedor no tiene JWT nuestro; se autentica con HMAC-SHA256 + ventana (regla 91.3.2)")
    public ResponseEntity<SalidaAvisoDeDesembolso> recibirAvisoDeDesembolso(
            String proveedorCodigo, String xFirma, String xTimestamp, String body) {
        var recibidor = avisos.getIfAvailable();
        if (recibidor == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var resultado = recibidor.recibir(new CU28RecibirAvisoDelProveedor.Entrada(xTimestamp, body, xFirma));
        if (resultado.resultado() == CU28RecibirAvisoDelProveedor.Resultado.FIRMA_INVALIDA) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        var respuesta = new SalidaAvisoDeDesembolso();
        switch (resultado.resultado()) {
            case PROCESADO -> {
                respuesta.setEstado(SalidaAvisoDeDesembolso.EstadoEnum.PROCESADO);
                respuesta.setEstadoDeLaOrden(resultado.estadoDeLaOrden());
            }
            case ILEGIBLE -> {
                respuesta.setEstado(SalidaAvisoDeDesembolso.EstadoEnum.DESCARTADO);
                respuesta.setMotivo("el cuerpo no es un aviso legible");
            }
            default -> {
                respuesta.setEstado(SalidaAvisoDeDesembolso.EstadoEnum.DESCARTADO);
                respuesta.setMotivo("no existe la orden de desembolso");
            }
        }
        return ResponseEntity.ok(respuesta);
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
}
