package bo.aportaya.erp.web;

import static bo.aportaya.erp.web.PermisosDeContabilidad.COMPRAS;
import static bo.aportaya.erp.web.PermisosDeContabilidad.CUENTAS_POR_PAGAR;
import static bo.aportaya.erp.web.PermisosDeContabilidad.PAGAR;
import static bo.aportaya.erp.web.PermisosDeContabilidad.REPORTES;

import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU103AprobarFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.web.generado.modelo.EntradaFactura;
import bo.aportaya.erp.web.generado.modelo.EntradaPago;
import bo.aportaya.erp.web.generado.modelo.EntradaReconfirmacion;
import bo.aportaya.erp.web.generado.modelo.EntradaResolucionDeTope;
import bo.aportaya.erp.web.generado.modelo.EntradaTope;
import bo.aportaya.erp.web.generado.modelo.OpcionesDeGasto;
import bo.aportaya.erp.web.generado.modelo.PaginaDeDocumentosSinAutor;
import bo.aportaya.erp.web.generado.modelo.SalidaFactura;
import bo.aportaya.erp.web.generado.modelo.SalidaTope;
import bo.aportaya.erp.web.generado.modelo.TipoDeDocumento;
import bo.aportaya.erp.web.generado.modelo.TopesDeCompra;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-103 · Cargar, aprobar y pagar una factura de proveedor. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class FacturasDeProveedorController extends CuentasDeProveedorController {

    private final CU103FacturaDeProveedor cu103;
    private final CU103AprobarFactura aprobarFactura;
    private final CU103OpcionesDeGasto opciones;
    private final CU211FijarTopeDeCompra topes;
    private final CU102ReconfirmarAutor autores;
    private final SesionDeLaPeticion sesion;

    protected FacturasDeProveedorController(
            CU103FacturaDeProveedor cu103,
            CU103AprobarFactura aprobarFactura,
            CU103OpcionesDeGasto opciones,
            CU211FijarTopeDeCompra topes,
            CU102ReconfirmarAutor autores,
            CU212ArchivoDeFactura archivos,
            CU210AnularDocumento cu210,
            ConsultarListadosDeErp listados,
            SesionDeLaPeticion sesion) {
        super(archivos, cu210, listados, sesion);
        this.cu103 = cu103;
        this.aprobarFactura = aprobarFactura;
        this.opciones = opciones;
        this.topes = topes;
        this.autores = autores;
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

    @Override
    @Permiso("CONTABILIDAD_ERP_COMPRAS")
    @PermisoAlternativo({CUENTAS_POR_PAGAR, REPORTES})
    public ResponseEntity<PaginaDeDocumentosSinAutor> listarDocumentosSinAutor(
            Integer limite, TipoDeDocumento despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-102", "sin-autor");
        return ResponseEntity.ok(MapeoDeFacturas.sinAutor(autores.pendientes(
                Optional.ofNullable(despuesDe).map(MapeoDeFacturas::tipo),
                Optional.ofNullable(despuesDeId),
                limite,
                sesion.actual())));
    }

    /** Reconfirma el sujeto del token, que pasa a responder por el documento. */
    @Override
    @Permiso("CONTABILIDAD_ERP_COMPRAS")
    @PermisoAlternativo({CUENTAS_POR_PAGAR})
    public ResponseEntity<Void> reconfirmarAutor(
            TipoDeDocumento documentoTipo, UUID documentoId, UUID idempotencyKey, EntradaReconfirmacion cuerpo) {
        Traza.marcarCasoDeUso("CU-102", documentoId.toString());
        autores.reconfirmar(MapeoDeFacturas.tipo(documentoTipo), documentoId, cuerpo.getMotivo(), sesion.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COMPRAS")
    @PermisoAlternativo({PermisosDeContabilidad.CUENTAS_POR_PAGAR})
    public ResponseEntity<OpcionesDeGasto> consultarOpcionesDeGasto() {
        Traza.marcarCasoDeUso("CU-103", "opciones");
        return ResponseEntity.ok(MapeoDeListados.opciones(opciones.consultar(sesion.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE")
    public ResponseEntity<SalidaFactura> aprobarOtraVezFacturaDeProveedor(UUID facturaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-103", facturaId.toString());
        return ResponseEntity.ok(MapeoDeFacturas.factura(aprobarFactura.aprobarOtraVez(facturaId, sesion.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE")
    @PermisoAlternativo({COMPRAS, CUENTAS_POR_PAGAR, PAGAR, REPORTES})
    public ResponseEntity<TopesDeCompra> consultarTopesDeCompra() {
        Traza.marcarCasoDeUso("CU-211", "consulta");
        return ResponseEntity.ok(MapeoDeFacturas.topes(topes.consultar(sesion.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE")
    public ResponseEntity<SalidaTope> proponerTopeDeCompra(UUID idempotencyKey, EntradaTope cuerpo) {
        Traza.marcarCasoDeUso("CU-211", "propuesta");
        var id = topes.proponer(
                new BigDecimal(cuerpo.getMonto()),
                cuerpo.getVigenteDesde(),
                cuerpo.getMotivo(),
                java.util.Optional.ofNullable(cuerpo.getCancelaTopeId()),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(new SalidaTope().topeId(id));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE")
    public ResponseEntity<Void> resolverTopeDeCompra(UUID topeId, UUID idempotencyKey, EntradaResolucionDeTope cuerpo) {
        Traza.marcarCasoDeUso("CU-211", topeId.toString());
        topes.resolver(
                topeId, cuerpo.getResultado() == EntradaResolucionDeTope.ResultadoEnum.CONFIRMADO, sesion.actual());
        return ResponseEntity.noContent().build();
    }
}
