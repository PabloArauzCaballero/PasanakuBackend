package bo.aportaya.erp.web;

import static bo.aportaya.erp.web.PermisosDeContabilidad.COBRAR;
import static bo.aportaya.erp.web.PermisosDeContabilidad.COMPRA_GRANDE;
import static bo.aportaya.erp.web.PermisosDeContabilidad.CUENTAS_POR_PAGAR;
import static bo.aportaya.erp.web.PermisosDeContabilidad.PAGAR;
import static bo.aportaya.erp.web.PermisosDeContabilidad.REPORTES;

import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Caso;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.web.generado.modelo.CobrosDeCuenta;
import bo.aportaya.erp.web.generado.modelo.EntradaAnulacionDeCobro;
import bo.aportaya.erp.web.generado.modelo.EntradaAnulacionDePago;
import bo.aportaya.erp.web.generado.modelo.EntradaResolucion;
import bo.aportaya.erp.web.generado.modelo.PaginaDeAnulaciones;
import bo.aportaya.erp.web.generado.modelo.PagosDeFactura;
import bo.aportaya.erp.web.generado.modelo.SalidaAnulacion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-210 · Anular. Una ruta por documento para que cada una exija el permiso de quien lo opera; quien pide y quien confirma
 * salen siempre del token. Abstracta por la misma razon que {@link ListadosDeErpController}.
 */
abstract class AnulacionesController extends ListadosDeErpController {

    private final CU210AnularDocumento cu210;
    private final ConsultarListadosDeErp listados;
    private final SesionDeLaPeticion sesion;

    protected AnulacionesController(
            CU210AnularDocumento cu210, ConsultarListadosDeErp listados, SesionDeLaPeticion sesion) {
        super(listados, sesion);
        this.cu210 = cu210;
        this.listados = listados;
        this.sesion = sesion;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")
    public ResponseEntity<SalidaAnulacion> pedirAnulacionDeFactura(
            UUID facturaId, UUID idempotencyKey, bo.aportaya.erp.web.generado.modelo.EntradaAnulacion cuerpo) {
        return pedir(
                new EntradaAnulacion(Tipo.FACTURA, facturaId, cuerpo.getMotivo(), Optional.empty(), Optional.empty()));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")
    public ResponseEntity<Void> resolverAnulacionDeFactura(
            UUID facturaId, UUID idempotencyKey, EntradaResolucion cuerpo) {
        return resolver(Tipo.FACTURA, facturaId, cuerpo);
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_PAGAR")
    public ResponseEntity<SalidaAnulacion> pedirAnulacionDePago(
            UUID pagoId, UUID idempotencyKey, EntradaAnulacionDePago cuerpo) {
        return pedir(new EntradaAnulacion(
                Tipo.PAGO,
                pagoId,
                cuerpo.getMotivo(),
                Optional.of(Caso.valueOf(cuerpo.getCaso().getValue())),
                Optional.ofNullable(cuerpo.getNumeroDevolucion()),
                Boolean.TRUE.equals(cuerpo.getSinOtraPersona())));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_PAGAR")
    public ResponseEntity<Void> resolverAnulacionDePago(UUID pagoId, UUID idempotencyKey, EntradaResolucion cuerpo) {
        return resolver(Tipo.PAGO, pagoId, cuerpo);
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COBRAR")
    public ResponseEntity<SalidaAnulacion> pedirAnulacionDeCuentaPorCobrar(
            UUID cuentaPorCobrarId, UUID idempotencyKey, bo.aportaya.erp.web.generado.modelo.EntradaAnulacion cuerpo) {
        return pedir(new EntradaAnulacion(
                Tipo.CUENTA_POR_COBRAR, cuentaPorCobrarId, cuerpo.getMotivo(), Optional.empty(), Optional.empty()));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COBRAR")
    public ResponseEntity<Void> resolverAnulacionDeCuentaPorCobrar(
            UUID cuentaPorCobrarId, UUID idempotencyKey, EntradaResolucion cuerpo) {
        return resolver(Tipo.CUENTA_POR_COBRAR, cuentaPorCobrarId, cuerpo);
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")
    @PermisoAlternativo({PAGAR, COBRAR, REPORTES})
    public ResponseEntity<PaginaDeAnulaciones> listarAnulacionesPendientes(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-210", "pendientes");
        return ResponseEntity.ok(MapeoDeAnulaciones.pagina(cu210.pendientes(
                Optional.ofNullable(despuesDe), Optional.ofNullable(despuesDeId), limite, sesion.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_PAGAR")
    @PermisoAlternativo({CUENTAS_POR_PAGAR, REPORTES, COMPRA_GRANDE})
    public ResponseEntity<PagosDeFactura> listarPagosDeFactura(UUID facturaId) {
        Traza.marcarCasoDeUso("CU-103", facturaId.toString());
        FacturasQueVeQuienPaga.exigirQueLeToque(facturaId, listados, sesion);
        return ResponseEntity.ok(MapeoDeAnulaciones.pagos(cu210.pagosDe(facturaId, sesion.actual())));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COBRAR")
    public ResponseEntity<SalidaAnulacion> pedirAnulacionDeCobro(
            UUID cobroId, UUID idempotencyKey, EntradaAnulacionDeCobro cuerpo) {
        return pedir(new EntradaAnulacion(
                Tipo.COBRO,
                cobroId,
                cuerpo.getMotivo(),
                Optional.of(Caso.valueOf(cuerpo.getCaso().getValue())),
                Optional.ofNullable(cuerpo.getNumeroDevolucion())));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COBRAR")
    public ResponseEntity<Void> resolverAnulacionDeCobro(UUID cobroId, UUID idempotencyKey, EntradaResolucion cuerpo) {
        return resolver(Tipo.COBRO, cobroId, cuerpo);
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_COBRAR")
    @PermisoAlternativo({REPORTES})
    public ResponseEntity<CobrosDeCuenta> listarCobrosDeCuenta(UUID cuentaId) {
        Traza.marcarCasoDeUso("CU-104", cuentaId.toString());
        return ResponseEntity.ok(MapeoDeAnulaciones.cobros(cu210.cobrosDe(cuentaId, sesion.actual())));
    }

    private ResponseEntity<SalidaAnulacion> pedir(EntradaAnulacion entrada) {
        Traza.marcarCasoDeUso("CU-210", entrada.documentoId().toString());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new SalidaAnulacion().anulacionId(cu210.pedir(entrada, sesion.actual())));
    }

    private ResponseEntity<Void> resolver(Tipo tipo, UUID documentoId, EntradaResolucion cuerpo) {
        Traza.marcarCasoDeUso("CU-210", documentoId.toString());
        cu210.resolver(
                tipo, documentoId, Resultado.valueOf(cuerpo.getResultado().getValue()), sesion.actual());
        return ResponseEntity.noContent().build();
    }
}
