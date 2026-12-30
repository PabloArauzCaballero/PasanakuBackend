package bo.aportaya.tarifas.web;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.tarifas.aplicacion.CU32EmitirFactura;
import bo.aportaya.tarifas.aplicacion.ConsultarImpuestos;
import bo.aportaya.tarifas.web.generado.FacturasApi;
import bo.aportaya.tarifas.web.generado.modelo.EntradaFactura;
import bo.aportaya.tarifas.web.generado.modelo.EntradaPedidoAnulacion;
import bo.aportaya.tarifas.web.generado.modelo.EntradaRechazoAnulacion;
import bo.aportaya.tarifas.web.generado.modelo.ImpuestoDelImporte;
import bo.aportaya.tarifas.web.generado.modelo.ImpuestosDeUnImporte;
import bo.aportaya.tarifas.web.generado.modelo.PedidoAnulacion;
import bo.aportaya.tarifas.web.generado.modelo.PedidosAnulacion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaFactura;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * La pagina de {@code /facturas}.
 *
 * <p>La consulta al servicio fiscal se hace **antes** de entrar al caso de uso, y por
 * eso esta aca: es una llamada de red, y una llamada de red dentro de la transaccion
 * es el invariante 6. Si el SIN no responde, CU-32 emite en contingencia con el CUFD
 * que ya tenia; lo que no hace es dejar la transaccion abierta esperando.
 */
@RestController
public class FacturasController implements FacturasApi {

    private final CU32EmitirFactura cu32;
    private final ConsultarImpuestos impuestos;
    private final SesionDeLaPeticion sesion;

    private final AnulacionesWeb anulaciones;

    public FacturasController(
            CU32EmitirFactura cu32,
            ConsultarImpuestos impuestos,
            SesionDeLaPeticion sesion,
            AnulacionesWeb anulaciones) {
        this.anulaciones = anulaciones;
        this.cu32 = cu32;
        this.impuestos = impuestos;
        this.sesion = sesion;
    }

    @Override
    @Permiso("FACTURA_EMITIR")
    @PermisoAlternativo({"SERVICIO_PUBLICIDAD", "SERVICIO_ERP"})
    public ResponseEntity<ImpuestosDeUnImporte> calcularImpuestos(
            LocalDate fecha, String monto, String moneda, Boolean incluidos) {
        Traza.marcarCasoDeUso("CU-32", "impuestos");
        var r = impuestos.de(Dinero.de(monto, Moneda.valueOf(moneda)), incluidos, fecha, sesion.actual());
        var salida = new ImpuestosDeUnImporte();
        salida.setNeto(MapeoDeTarifas.dinero(r.neto()));
        salida.setTotal(MapeoDeTarifas.dinero(r.total()));
        salida.setImpuestos(r.lineas().stream()
                .map(l -> {
                    var linea = new ImpuestoDelImporte();
                    linea.setImpuestoId(l.impuesto().id());
                    linea.setCodigo(l.impuesto().codigo());
                    linea.setAlicuota(l.impuesto().alicuota().toPlainString());
                    linea.setMetodo(ImpuestoDelImporte.MetodoEnum.fromValue(
                            l.impuesto().metodo().name()));
                    linea.setMonto(MapeoDeTarifas.dinero(l.monto()));
                    return linea;
                })
                .toList());
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("FACTURA_EMITIR")
    public ResponseEntity<SalidaFactura> emitirFactura(EntradaFactura cuerpo) {
        Traza.marcarCasoDeUso("CU-32", cuerpo.getDevengoId().toString());

        var consulta = cu32.consultarAlServicio();

        var salida = cu32.emitir(
                new CU32EmitirFactura.EntradaFactura(
                        cuerpo.getDevengoId(),
                        cuerpo.getMontoIva() == null ? null : MapeoDeTarifas.dinero(cuerpo.getMontoIva()),
                        cuerpo.getUrlPdf()),
                consulta,
                sesion.actual());

        var respuesta = new SalidaFactura();
        respuesta.setFacturaId(salida.facturaId());
        respuesta.setCuf(salida.cuf());
        respuesta.setNumeroFactura(salida.numeroFactura());
        respuesta.setEstadoFiscal(SalidaFactura.EstadoFiscalEnum.fromValue(salida.estadoFiscal()));
        respuesta.setEventoSignificativoId(salida.eventoSignificativoId());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("FACTURA_ANULACION_PEDIR")
    @PermisoAlternativo("FACTURA_ANULACION_APROBAR")
    public ResponseEntity<PedidosAnulacion> consultarAnulacionesDeFactura() {
        return ResponseEntity.ok(anulaciones.panorama());
    }

    @Override
    @Permiso("FACTURA_ANULACION_PEDIR")
    public ResponseEntity<PedidoAnulacion> pedirAnulacionDeFactura(UUID idempotencyKey, EntradaPedidoAnulacion cuerpo) {
        return ResponseEntity.status(HttpStatus.CREATED).body(anulaciones.pedir(idempotencyKey, cuerpo));
    }

    @Override
    @Permiso("FACTURA_ANULACION_APROBAR")
    public ResponseEntity<PedidoAnulacion> aprobarAnulacionDeFactura(UUID pedidoId, UUID idempotencyKey) {
        return ResponseEntity.ok(anulaciones.aprobar(pedidoId));
    }

    @Override
    @Permiso("FACTURA_ANULACION_APROBAR")
    public ResponseEntity<PedidoAnulacion> rechazarAnulacionDeFactura(
            UUID pedidoId, UUID idempotencyKey, EntradaRechazoAnulacion cuerpo) {
        return ResponseEntity.ok(anulaciones.rechazar(pedidoId, cuerpo.getMotivo()));
    }
}
