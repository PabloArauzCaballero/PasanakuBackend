package bo.aportaya.erp.web;

import static bo.aportaya.erp.web.PermisosDeContabilidad.APROBAR_GASTOS;
import static bo.aportaya.erp.web.PermisosDeContabilidad.REPORTES;

import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU103AprobarFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.aplicacion.RendirGastos;
import bo.aportaya.erp.dominio.GastoDeRendicion;
import bo.aportaya.erp.dominio.RendicionPresentada;
import bo.aportaya.erp.web.generado.modelo.EntradaRendicion;
import bo.aportaya.erp.web.generado.modelo.EntradaResolucionDeRendicion;
import bo.aportaya.erp.web.generado.modelo.GastoRendido;
import bo.aportaya.erp.web.generado.modelo.RendicionDeGastos;
import bo.aportaya.erp.web.generado.modelo.RendicionesDeGastos;
import bo.aportaya.erp.web.generado.modelo.SalidaRendicion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** RendicionPresentada de gastos. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class RendicionesController extends FlujoDeCajaController {

    private ObjectProvider<RendirGastos> rendiciones;
    private final SesionDeLaPeticion sesion;

    protected RendicionesController(
            CU103FacturaDeProveedor cu103,
            CU103AprobarFactura aprobarFactura,
            CU103OpcionesDeGasto opciones,
            CU211FijarTopeDeCompra topes,
            CU102ReconfirmarAutor autores,
            CU212ArchivoDeFactura archivos,
            CU210AnularDocumento cu210,
            ConsultarListadosDeErp listados,
            SesionDeLaPeticion sesion) {
        super(cu103, aprobarFactura, opciones, topes, autores, archivos, cu210, listados, sesion);
        this.sesion = sesion;
    }

    @Autowired
    void conRendiciones(ObjectProvider<RendirGastos> rendiciones) {
        this.rendiciones = rendiciones;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_RENDIR_GASTOS")
    @PermisoAlternativo({APROBAR_GASTOS, REPORTES})
    public ResponseEntity<RendicionesDeGastos> listarRendiciones() {
        Traza.marcarCasoDeUso("CU-103", "rendiciones");
        return ResponseEntity.ok(new RendicionesDeGastos()
                .items(rendiciones.getObject().ultimas(sesion.actual()).stream()
                        .map(RendicionesController::mapear)
                        .toList()));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_RENDIR_GASTOS")
    public ResponseEntity<SalidaRendicion> rendirGastos(UUID idempotencyKey, EntradaRendicion cuerpo) {
        Traza.marcarCasoDeUso("CU-103", "rendicion");
        var gastos = cuerpo.getGastos().stream()
                .map(g -> new GastoDeRendicion(
                        g.getFecha(),
                        java.util.Objects.toString(g.getEmisor(), "").strip(),
                        g.getDescripcion().strip(),
                        g.getNumeroComprobante().strip(),
                        new BigDecimal(g.getMonto())))
                .toList();
        var id = rendiciones
                .getObject()
                .rendir(cuerpo.getMotivo().strip(), cuerpo.getMoneda().getValue(), gastos, sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(new SalidaRendicion().rendicionId(id));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_APROBAR_GASTOS")
    public ResponseEntity<Void> resolverRendicion(
            UUID rendicionId, UUID idempotencyKey, EntradaResolucionDeRendicion cuerpo) {
        Traza.marcarCasoDeUso("CU-103", rendicionId.toString());
        rendiciones
                .getObject()
                .resolver(
                        rendicionId,
                        cuerpo.getResultado() == EntradaResolucionDeRendicion.ResultadoEnum.APROBADA,
                        cuerpo.getMotivo(),
                        sesion.actual());
        return ResponseEntity.noContent().build();
    }

    private static RendicionDeGastos mapear(RendicionPresentada r) {
        return new RendicionDeGastos()
                .rendicionId(r.id())
                .motivo(r.motivo())
                .total(Importes.dinero(r.total(), r.moneda()))
                .registradaEn(r.registradaEn())
                .rendidaPorLaSesion(r.propia())
                .estado(RendicionDeGastos.EstadoEnum.fromValue(r.estado()))
                .respuesta(r.respuesta())
                .gastos(r.gastos().stream()
                        .map(g -> new GastoRendido()
                                .fecha(g.fecha())
                                .emisor(g.emisor())
                                .descripcion(g.descripcion())
                                .numeroComprobante(g.numeroComprobante())
                                .monto(g.monto().setScale(2).toPlainString()))
                        .toList());
    }
}
