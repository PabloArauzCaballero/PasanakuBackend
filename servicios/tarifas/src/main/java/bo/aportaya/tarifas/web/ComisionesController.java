package bo.aportaya.tarifas.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.seguridad.ActorAutenticado;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import bo.aportaya.tarifas.aplicacion.CU33RechazarDevolucion;
import bo.aportaya.tarifas.aplicacion.DevolucionParaElReclamo;
import bo.aportaya.tarifas.aplicacion.DevolucionesPendientes;
import bo.aportaya.tarifas.aplicacion.SimularCosto;
import bo.aportaya.tarifas.dominio.CalculoDeComision;
import bo.aportaya.tarifas.web.generado.ComisionesApi;
import bo.aportaya.tarifas.web.generado.modelo.AceptarCotizacion200Response;
import bo.aportaya.tarifas.web.generado.modelo.DevolucionDeUnReclamo;
import bo.aportaya.tarifas.web.generado.modelo.EntradaCotizacion;
import bo.aportaya.tarifas.web.generado.modelo.EntradaDevolucion;
import bo.aportaya.tarifas.web.generado.modelo.EntradaRechazo;
import bo.aportaya.tarifas.web.generado.modelo.HechoSimulable;
import bo.aportaya.tarifas.web.generado.modelo.LineaDesglose;
import bo.aportaya.tarifas.web.generado.modelo.PaginaDeDevolucionesPendientes;
import bo.aportaya.tarifas.web.generado.modelo.SalidaCotizacion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaDevolucion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaSolicitudDevolucion;
import bo.aportaya.tarifas.web.generado.modelo.SimulacionDeCosto;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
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

    private static final String OPERAR = "BILLETERA_OPERAR";
    /** El unico hecho que el servicio puede cotizar: la compra a un aliado que nucleo-financiero esta pagando. */
    private static final String COMPRA_A_ALIADO = "COMPRA_A_ALIADO";

    private final CU30CotizarComision cu30;
    private final CU33DevolverComision cu33;
    private final SesionDeLaPeticion sesion;
    private final CuatroOjos cuatroOjos;
    private final ObjectProvider<SimularCosto> simulacion;

    public ComisionesController(
            CU30CotizarComision cu30,
            CU33DevolverComision cu33,
            SesionDeLaPeticion sesion,
            CuatroOjos cuatroOjos,
            ObjectProvider<SimularCosto> simulacion) {
        this.cu30 = cu30;
        this.cu33 = cu33;
        this.sesion = sesion;
        this.cuatroOjos = cuatroOjos;
        this.simulacion = simulacion;
    }

    @Override
    @Publico(
            "CU-30: el precio se puede saber antes de tener cuenta; solo lectura, sin datos de nadie, con limite en Kong")
    public ResponseEntity<SimulacionDeCosto> consultarCostoDeOperacion(
            HechoSimulable hecho, String monto, String moneda) {
        Traza.marcarCasoDeUso("CU-30", "simulacion");
        var costo = simulacion
                .getObject()
                .simular(hecho.getValue(), Dinero.de(monto, Moneda.valueOf(moneda)), Traza.actual());
        var respuesta = new SimulacionDeCosto();
        respuesta.setHecho(hecho);
        respuesta.setMonto(MapeoDeTarifas.dinero(costo.importe()));
        respuesta.setMontoComision(MapeoDeTarifas.dinero(costo.comision()));
        respuesta.setMontoImpuesto(MapeoDeTarifas.dinero(costo.impuesto()));
        respuesta.setMontoTotal(MapeoDeTarifas.dinero(costo.total()));
        respuesta.setDesglose(desglose(costo.desglose()));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(respuesta);
    }

    private static List<LineaDesglose> desglose(List<CalculoDeComision.LineaDesglose> lineas) {
        return lineas.stream()
                .map(l -> {
                    var linea = new LineaDesglose();
                    linea.setConcepto(l.concepto());
                    linea.setDetalle(l.detalle());
                    linea.setMonto(MapeoDeTarifas.dinero(l.monto()));
                    return linea;
                })
                .toList();
    }

    /**
     * La cotiza quien opera su billetera. La alternativa es la identidad de servicio de {@code publicidad}, que llega
     * reenviada por {@code nucleo-financiero} al pagarle a un aliado una compra entregada: ningun rol de persona la
     * tiene, y con ella solo se cotiza ESE hecho ({@link #exigirAlcanceDelServicio}).
     */
    @Override
    @Permiso("BILLETERA_OPERAR")
    @PermisoAlternativo("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaCotizacion> cotizarComision(UUID idempotencyKey, EntradaCotizacion cuerpo) {
        Traza.marcarCasoDeUso("CU-30", cuerpo.getHechoGenerador());
        exigirAlcanceDelServicio(cuerpo);

        var salida = cu30.cotizar(
                new CU30CotizarComision.EntradaCotizacion(
                        idempotencyKey.toString(),
                        cuerpo.getCodigoTarifario(),
                        cuerpo.getHechoGenerador(),
                        cuerpo.getReferenciaTipo().getValue(),
                        cuerpo.getReferenciaId(),
                        MapeoDeTarifas.dinero(cuerpo.getMontoBase()),
                        Optional.ofNullable(cuerpo.getGrupoId())),
                sesion.actual());

        var respuesta = new SalidaCotizacion();
        respuesta.setCotizacionId(salida.cotizacionId());
        respuesta.setMontoBase(cuerpo.getMontoBase());
        respuesta.setMontoComision(MapeoDeTarifas.dinero(salida.montoComision()));
        respuesta.setMontoImpuesto(MapeoDeTarifas.dinero(salida.montoImpuesto()));
        respuesta.setMontoTotal(MapeoDeTarifas.dinero(salida.montoTotal()));
        respuesta.setDesglose(desglose(salida.desglose()));
        respuesta.setValidaHasta(salida.validaHasta());
        respuesta.setEsNueva(salida.esNueva());

        var estado = salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    /** Quien entro sin {@code BILLETERA_OPERAR} entro por la alternativa: solo cotiza la compra a un aliado. */
    private void exigirAlcanceDelServicio(EntradaCotizacion cuerpo) {
        boolean operaSuBilletera = sesion.permisos().contains(OPERAR)
                || OPERAR.equals(sesion.actual().rol());
        if (!operaSuBilletera && !COMPRA_A_ALIADO.equals(cuerpo.getHechoGenerador())) {
            throw new AccessDeniedException("el servicio solo cotiza " + COMPRA_A_ALIADO);
        }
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

    private ObjectProvider<DevolucionesPendientes> pendientes;
    private ObjectProvider<CU33RechazarDevolucion> rechazo;
    private ObjectProvider<DevolucionParaElReclamo> paraElReclamo;

    /** Por setter: el constructor no cambia. */
    @Autowired
    void conPendientes(
            ObjectProvider<DevolucionesPendientes> pendientes,
            ObjectProvider<CU33RechazarDevolucion> rechazo,
            ObjectProvider<DevolucionParaElReclamo> paraElReclamo) {
        this.pendientes = pendientes;
        this.rechazo = rechazo;
        this.paraElReclamo = paraElReclamo;
    }

    // Lectura entre servicios, solo con identidad de SERVICIO (regla 98.6): ninguna persona la abre.
    @Override
    @Permiso("SERVICIO_CUMPLIMIENTO")
    public ResponseEntity<DevolucionDeUnReclamo> consultarDevolucionParaElReclamo(UUID devolucionId) {
        Traza.marcarCasoDeUso("CU-33", devolucionId.toString());
        return ResponseEntity.ok(MapeoDeDevolucionesPendientes.deUnReclamo(
                paraElReclamo.getObject().ver(devolucionId)));
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<Void> rechazarDevolucionDeComision(UUID devolucionId, EntradaRechazo cuerpo) {
        Traza.marcarCasoDeUso("CU-33", devolucionId.toString());
        cuatroOjos.actor();
        rechazo.getObject().rechazar(devolucionId, cuerpo.getMotivo(), sesion.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<PaginaDeDevolucionesPendientes> listarDevolucionesPendientes(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-33", "pendientes");
        // Un cursor a medias es entrada mal formada (400 AP-VAL-02), no una regla del caso de uso.
        if ((despuesDe == null) != (despuesDeId == null)) {
            throw new jakarta.validation.ConstraintViolationException("cursor a medias", java.util.Set.of());
        }
        return ResponseEntity.ok(MapeoDeDevolucionesPendientes.pagina(
                pendientes.getObject().listar(despuesDe, despuesDeId, limite, sesion.actual())));
    }
}
