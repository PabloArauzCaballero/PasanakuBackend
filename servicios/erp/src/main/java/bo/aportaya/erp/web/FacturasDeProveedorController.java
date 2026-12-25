package bo.aportaya.erp.web;

import bo.aportaya.erp.aplicacion.CU103AprobarFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.web.generado.modelo.EntradaFactura;
import bo.aportaya.erp.web.generado.modelo.EntradaPago;
import bo.aportaya.erp.web.generado.modelo.SalidaFactura;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-103 · Cargar, aprobar y pagar una factura de proveedor. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class FacturasDeProveedorController extends ListadosDeErpController {

    private final CU103FacturaDeProveedor cu103;
    private final CU103AprobarFactura aprobarFactura;
    private final SesionDeLaPeticion sesion;

    protected FacturasDeProveedorController(
            CU103FacturaDeProveedor cu103,
            CU103AprobarFactura aprobarFactura,
            ConsultarListadosDeErp listados,
            SesionDeLaPeticion sesion) {
        super(listados, sesion);
        this.cu103 = cu103;
        this.aprobarFactura = aprobarFactura;
        this.sesion = sesion;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")
    public ResponseEntity<SalidaFactura> registrarFacturaDeProveedor(UUID idempotencyKey, EntradaFactura cuerpo) {
        Traza.marcarCasoDeUso("CU-103", cuerpo.getNumeroFactura());

        var salida = cu103.registrar(MapeoDeFacturas.factura(cuerpo), sesion.actual());

        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeFacturas.factura(salida));
    }

    /** Aprueba el sujeto del token. Con el permiso de cuentas por pagar hasta que se siembre el propio de aprobar (ADR-095). */
    @Override
    @Permiso("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")
    public ResponseEntity<SalidaFactura> aprobarFacturaDeProveedor(UUID facturaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-103", facturaId.toString());
        return ResponseEntity.ok(MapeoDeFacturas.factura(aprobarFactura.aprobar(facturaId, sesion.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_PAGAR")
    public ResponseEntity<SalidaFactura> pagarFacturaDeProveedor(
            UUID facturaId, UUID idempotencyKey, EntradaPago cuerpo) {
        Traza.marcarCasoDeUso("CU-103", facturaId.toString());

        var salida = cu103.pagar(MapeoDeFacturas.pago(facturaId, idempotencyKey, cuerpo), sesion.actual());

        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeFacturas.factura(salida));
    }
}
