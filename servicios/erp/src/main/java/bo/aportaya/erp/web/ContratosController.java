package bo.aportaya.erp.web;

import static bo.aportaya.erp.web.PermisosDeContabilidad.COMPRAS;
import static bo.aportaya.erp.web.PermisosDeContabilidad.REPORTES;

import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU103AprobarFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.aplicacion.ContratosConProveedores;
import bo.aportaya.erp.dominio.AltaDeContrato;
import bo.aportaya.erp.web.generado.modelo.ContratoConProveedor;
import bo.aportaya.erp.web.generado.modelo.ContratosConProveedor;
import bo.aportaya.erp.web.generado.modelo.EntradaContrato;
import bo.aportaya.erp.web.generado.modelo.SalidaContrato;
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

/** Contratos con proveedores. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class ContratosController extends RendicionesController {

    private ObjectProvider<ContratosConProveedores> contratos;
    private final SesionDeLaPeticion sesion;

    protected ContratosController(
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
    void conContratos(ObjectProvider<ContratosConProveedores> contratos) {
        this.contratos = contratos;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_CONTRATOS")
    @PermisoAlternativo({COMPRAS, REPORTES})
    public ResponseEntity<ContratosConProveedor> listarContratosConProveedor() {
        Traza.marcarCasoDeUso("CU-102", "contratos");
        var lista = contratos.getObject().lista(sesion.actual());
        return ResponseEntity.ok(new ContratosConProveedor()
                .diasDeAviso(lista.diasDeAviso())
                .truncado(lista.truncado())
                .items(lista.items().stream()
                        .map(c -> {
                            var d = c.contrato().datos();
                            var salida = new ContratoConProveedor()
                                    .contratoId(c.contrato().id())
                                    .terceroId(d.terceroId())
                                    .proveedor(c.contrato().proveedor())
                                    .numero(d.numero())
                                    .objeto(d.objeto())
                                    .fechaInicio(d.inicio())
                                    .fechaFin(d.fin())
                                    .situacion(ContratoConProveedor.SituacionEnum.fromValue(
                                            c.situacion().name()))
                                    .diasParaVencer(c.diasParaVencer());
                            if (d.monto() != null) {
                                salida.monto(
                                        Importes.dinero(d.monto(), d.moneda().strip()));
                            }
                            return salida;
                        })
                        .toList()));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_CONTRATOS")
    public ResponseEntity<SalidaContrato> registrarContratoConProveedor(UUID idempotencyKey, EntradaContrato cuerpo) {
        Traza.marcarCasoDeUso("CU-102", cuerpo.getTerceroId().toString());
        var id = contratos
                .getObject()
                .registrar(
                        new AltaDeContrato(
                                cuerpo.getTerceroId(),
                                cuerpo.getNumero().strip(),
                                cuerpo.getObjeto().strip(),
                                cuerpo.getFechaInicio(),
                                cuerpo.getFechaFin(),
                                cuerpo.getMonto() == null ? null : new BigDecimal(cuerpo.getMonto()),
                                cuerpo.getMoneda() == null
                                        ? null
                                        : cuerpo.getMoneda().getValue(),
                                cuerpo.getReemplazaA()),
                        sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(new SalidaContrato().contratoId(id));
    }
}
