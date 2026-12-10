package bo.aportaya.tarifas.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.ActorAutenticado;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import bo.aportaya.tarifas.dominio.SegmentoAplicable;
import bo.aportaya.tarifas.web.generado.ComisionesApi;
import bo.aportaya.tarifas.web.generado.modelo.AceptarCotizacion200Response;
import bo.aportaya.tarifas.web.generado.modelo.EntradaCobro;
import bo.aportaya.tarifas.web.generado.modelo.EntradaCotizacion;
import bo.aportaya.tarifas.web.generado.modelo.EntradaDevengo;
import bo.aportaya.tarifas.web.generado.modelo.EntradaDevolucion;
import bo.aportaya.tarifas.web.generado.modelo.LineaDesglose;
import bo.aportaya.tarifas.web.generado.modelo.SalidaCobro;
import bo.aportaya.tarifas.web.generado.modelo.SalidaCotizacion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaDevengo;
import bo.aportaya.tarifas.web.generado.modelo.SalidaDevolucion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaSolicitudDevolucion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /comisiones}: cotizar, devengar, cobrar y devolver.
 *
 * <p>Cotizar y devengar son dos actos y no uno: **lo que se cotiza es lo que se cobra**
 * (R-TAR-02), y separarlos es lo que permite mostrarle el precio a alguien antes de que
 * se comprometa, sin haberle creado todavia ninguna deuda.
 */
@RestController
public class ComisionesController implements ComisionesApi {

    private final CU30CotizarComision cu30;
    private final CU31DevengarComision cu31;
    private final CU33DevolverComision cu33;
    private final SesionDeLaPeticion sesion;
    private final CuatroOjos cuatroOjos;

    public ComisionesController(
            CU30CotizarComision cu30,
            CU31DevengarComision cu31,
            CU33DevolverComision cu33,
            SesionDeLaPeticion sesion,
            CuatroOjos cuatroOjos) {
        this.cu30 = cu30;
        this.cu31 = cu31;
        this.cu33 = cu33;
        this.sesion = sesion;
        this.cuatroOjos = cuatroOjos;
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaCotizacion> cotizarComision(UUID idempotencyKey, EntradaCotizacion cuerpo) {
        Traza.marcarCasoDeUso("CU-30", cuerpo.getHechoGenerador());

        var salida = cu30.cotizar(
                new CU30CotizarComision.EntradaCotizacion(
                        idempotencyKey.toString(),
                        cuerpo.getCodigoTarifario(),
                        cuerpo.getHechoGenerador(),
                        cuerpo.getReferenciaTipo().getValue(),
                        cuerpo.getReferenciaId(),
                        MapeoDeTarifas.dinero(cuerpo.getMontoBase()),
                        Optional.ofNullable(cuerpo.getGrupoId()),
                        MapeoDeTarifas.dineroOpcional(cuerpo.getDescuento()),
                        segmento(cuerpo.getSegmentoCodigo())),
                sesion.actual());

        var respuesta = new SalidaCotizacion();
        respuesta.setCotizacionId(salida.cotizacionId());
        respuesta.setMontoComision(MapeoDeTarifas.dinero(salida.montoComision()));
        respuesta.setMontoImpuesto(MapeoDeTarifas.dinero(salida.montoImpuesto()));
        respuesta.setMontoTotal(MapeoDeTarifas.dinero(salida.montoTotal()));
        respuesta.setDesglose(salida.desglose().stream()
                .map(l -> {
                    var linea = new LineaDesglose();
                    linea.setConcepto(l.concepto());
                    linea.setDetalle(l.detalle());
                    linea.setMonto(MapeoDeTarifas.dinero(l.monto()));
                    return linea;
                })
                .toList());
        respuesta.setValidaHasta(salida.validaHasta());
        respuesta.setEsNueva(salida.esNueva());

        var estado = salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    /**
     * El segmento que rige, tal como lo resolvio CU-36.
     *
     * <p>El contrato manda el codigo y no la eleccion entera. Se rearma con el motivo
     * escrito para que la cotizacion diga POR QUE aplico ese precio: una comision sin
     * motivo es la que despues nadie puede explicarle al cliente.
     */
    private Optional<SegmentoAplicable.Eleccion> segmento(String codigo) {
        return Optional.ofNullable(codigo)
                .map(c -> new SegmentoAplicable.Eleccion(c, "Segmento resuelto por CU-36 antes de cotizar", true));
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<AceptarCotizacion200Response> aceptarCotizacion(UUID cotizacionId) {
        Traza.marcarCasoDeUso("CU-30", cotizacionId.toString());

        var respuesta = new AceptarCotizacion200Response();
        respuesta.setAceptada(cu30.aceptar(cotizacionId, sesion.actual()));
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaDevengo> devengarComision(UUID idempotencyKey, EntradaDevengo cuerpo) {
        Traza.marcarCasoDeUso("CU-31", cuerpo.getCotizacionId().toString());

        var salida = cu31.devengar(
                new CU31DevengarComision.EntradaDevengo(
                        idempotencyKey.toString(),
                        cuerpo.getCotizacionId(),
                        cuerpo.getTarifarioId(),
                        cuerpo.getReferenciaTipo().getValue(),
                        cuerpo.getReferenciaId(),
                        cuerpo.getUsuarioObligadoId(),
                        Optional.ofNullable(cuerpo.getGrupoId()),
                        MapeoDeTarifas.ceroSiFalta(cuerpo.getDescuento(), cuerpo.getDescuento()),
                        Boolean.TRUE.equals(cuerpo.getExentoTotal())),
                sesion.actual());

        var respuesta = new SalidaDevengo();
        respuesta.setDevengoId(salida.devengoId());
        respuesta.setCargoId(salida.cargoId());
        respuesta.setEstado(SalidaDevengo.EstadoEnum.fromValue(salida.estado()));
        respuesta.setMontoTotal(MapeoDeTarifas.dinero(salida.montoTotal()));
        respuesta.setEsNuevo(salida.esNuevo());

        var estado = salida.esNuevo() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    /**
     * H2.S1.M8 (supuesto a confirmar con Pablo): el cobro de la comision ya no lo marca una persona. Es una linea del
     * mismo QR del aporte y {@code tarifas} la anota sola al consumir {@code aportes.comision_de_orden_cobrada}
     * ({@code DevengarComisionDeOrdenCobrada}). Responde 410 sin efecto (contrato 3.2.0).
     */
    @Deprecated
    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaCobro> anotarCobroDeComision(
            UUID devengoId,
            // Repetido a proposito: sin esto un POST sin cuerpo recibiria 415 en vez del 410 del retiro.
            @org.springframework.web.bind.annotation.RequestBody(required = false) EntradaCobro cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(31, 6),
                "El cobro de la comision ya no se anota a mano: se anota solo cuando se cobra el QR del aporte.");
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<SalidaSolicitudDevolucion> solicitarDevolucionDeComision(
            UUID idempotencyKey, UUID devengoId, EntradaDevolucion cuerpo) {
        Traza.marcarCasoDeUso("CU-33", devengoId.toString());
        // El solicitante es el actor del token y exige sesion: la firma es de una persona (P-13).
        cuatroOjos.actor();

        var salida = cu33.solicitar(
                new CU33DevolverComision.EntradaSolicitud(
                        devengoId,
                        cuerpo.getMotivo().getValue(),
                        cuerpo.getDetalle(),
                        MapeoDeTarifas.dinero(cuerpo.getMonto()),
                        cuerpo.getForma().getValue(),
                        Optional.ofNullable(cuerpo.getReclamoId()),
                        // B-02 · R-TAR-18: antes la clave llegaba y se descartaba.
                        idempotencyKey.toString()),
                sesion.actual());

        var respuesta = new SalidaSolicitudDevolucion();
        respuesta.setDevolucionId(salida.devolucionId());
        respuesta.setEstado(SalidaSolicitudDevolucion.EstadoEnum.fromValue(salida.estado()));
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<SalidaDevolucion> autorizarDevolucionDeComision(UUID devolucionId) {
        Traza.marcarCasoDeUso("CU-33", devolucionId.toString());
        var ctx = sesion.actual();
        UUID solicitante = cu33.solicitadaPor(devolucionId, ctx);
        // AP-CU33-04 · R-TAR-22: otra persona, con su propio token (P-13).
        cuatroOjos.segundaFirma(ActorAutenticado.registrado(solicitante, null), CodigoError.de(33, 4));

        var salida = cu33.autorizar(devolucionId, ctx);

        var respuesta = new SalidaDevolucion();
        respuesta.setDevolucionId(salida.devolucionId());
        respuesta.setNotaCreditoId(salida.notaCreditoId());
        respuesta.setCuf(salida.cuf());
        respuesta.setDevolucionTotal(salida.devolucionTotal());
        respuesta.setDisponibleRestante(MapeoDeTarifas.dinero(salida.disponibleRestante()));
        return ResponseEntity.ok(respuesta);
    }
}
