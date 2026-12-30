package bo.aportaya.erp.web;

import static bo.aportaya.erp.web.PermisosDeContabilidad.CUENTAS_POR_PAGAR;
import static bo.aportaya.erp.web.PermisosDeContabilidad.PAGAR;
import static bo.aportaya.erp.web.PermisosDeContabilidad.REPORTES;

import bo.aportaya.erp.aplicacion.CU102CuentaDeProveedor;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.dominio.CuentaBancaria;
import bo.aportaya.erp.web.generado.modelo.CuentaDeProveedor;
import bo.aportaya.erp.web.generado.modelo.CuentasDeProveedor;
import bo.aportaya.erp.web.generado.modelo.EntradaCuentaDeProveedor;
import bo.aportaya.erp.web.generado.modelo.EntradaResolucionDeCuenta;
import bo.aportaya.erp.web.generado.modelo.SalidaCuentaDeProveedor;
import bo.aportaya.erp.web.generado.modelo.TipoDeCuentaBancaria;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-102 · La cuenta bancaria de un proveedor. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class CuentasDeProveedorController extends ArchivosDeFacturaController {

    private CU102CuentaDeProveedor cuentas;
    private final SesionDeLaPeticion sesion;

    protected CuentasDeProveedorController(
            CU212ArchivoDeFactura archivos,
            CU210AnularDocumento cu210,
            ConsultarListadosDeErp listados,
            SesionDeLaPeticion sesion) {
        super(archivos, cu210, listados, sesion);
        this.sesion = sesion;
    }

    /** Por aca y no por el constructor, que ya arrastra los casos de uso de cinco clases. */
    @Autowired
    void conCuentas(CU102CuentaDeProveedor cuentas) {
        this.cuentas = cuentas;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COMPRAS")
    @PermisoAlternativo({CUENTAS_POR_PAGAR, PAGAR, REPORTES})
    public ResponseEntity<CuentasDeProveedor> listarCuentasDeProveedor(UUID terceroId) {
        Traza.marcarCasoDeUso("CU-102", terceroId.toString());
        return ResponseEntity.ok(new CuentasDeProveedor()
                .items(cuentas.consultar(terceroId, sesion.actual()).stream()
                        .map(CuentasDeProveedorController::mapear)
                        .toList()));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COMPRAS")
    @PermisoAlternativo({CUENTAS_POR_PAGAR})
    public ResponseEntity<SalidaCuentaDeProveedor> proponerCuentaDeProveedor(
            UUID terceroId, UUID idempotencyKey, EntradaCuentaDeProveedor cuerpo) {
        Traza.marcarCasoDeUso("CU-102", terceroId.toString());
        var id = cuentas.proponer(
                terceroId,
                new CuentaBancaria.Datos(
                        cuerpo.getEntidadFinanciera().strip(),
                        cuerpo.getTipoCuenta().getValue(),
                        cuerpo.getMoneda().getValue(),
                        cuerpo.getMotivo().strip()),
                cuerpo.getNumeroCuenta(),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(new SalidaCuentaDeProveedor().cuentaId(id));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COMPRAS")
    @PermisoAlternativo({CUENTAS_POR_PAGAR})
    public ResponseEntity<Void> resolverCuentaDeProveedor(
            UUID terceroId, UUID cuentaId, UUID idempotencyKey, EntradaResolucionDeCuenta cuerpo) {
        Traza.marcarCasoDeUso("CU-102", cuentaId.toString());
        cuentas.resolver(
                terceroId,
                cuentaId,
                cuerpo.getResultado() == EntradaResolucionDeCuenta.ResultadoEnum.CONFIRMADA,
                cuerpo.getNumeroCuenta(),
                sesion.actual());
        return ResponseEntity.noContent().build();
    }

    private static CuentaDeProveedor mapear(CuentaBancaria c) {
        return new CuentaDeProveedor()
                .cuentaId(c.id())
                .entidadFinanciera(c.datos().entidad())
                .tipoCuenta(TipoDeCuentaBancaria.fromValue(c.datos().tipo()))
                .numeroEnmascarado(c.enmascarado())
                .moneda(c.datos().moneda())
                .motivo(c.datos().motivo())
                .estado(CuentaDeProveedor.EstadoEnum.fromValue(c.estado()))
                .propuestaEn(c.propuestaEn())
                .propuestaPorLaSesion(c.propuestaPorLaSesion())
                .pagableDesde(c.pagableDesde().orElse(null));
    }
}
