package bo.aportaya.erp.web;

import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU103AprobarFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.ConsultarLibrosDeErp;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.dominio.RenglonDeLibro;
import bo.aportaya.erp.web.generado.modelo.LibroDelMes;
import bo.aportaya.erp.web.generado.modelo.RenglonDelLibro;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** Libros de compras y ventas. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class LibrosController extends FacturasDeProveedorController {

    private ObjectProvider<ConsultarLibrosDeErp> libros;
    private final SesionDeLaPeticion sesion;

    protected LibrosController(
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
    void conLibros(ObjectProvider<ConsultarLibrosDeErp> libros) {
        this.libros = libros;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_REPORTES")
    public ResponseEntity<LibroDelMes> consultarLibroDeErp(String tipo, Integer anio, Integer mes) {
        Traza.marcarCasoDeUso("CU-106", "libro-" + tipo);
        var libro = libros.getObject().del("COMPRAS".equals(tipo), anio, mes, sesion.actual());
        return ResponseEntity.ok(new LibroDelMes()
                .renglones(
                        libro.renglones().stream().map(LibrosController::mapear).toList())
                .truncado(libro.truncado())
                .ventasSinFecha(libro.ventasSinFecha()));
    }

    private static RenglonDelLibro mapear(RenglonDeLibro r) {
        var salida = new RenglonDelLibro()
                .documentoId(r.documentoId())
                .clase(RenglonDelLibro.ClaseEnum.fromValue(r.clase()))
                .fecha(r.fecha())
                .numero(r.numero())
                .contraparte(r.contraparte())
                .documentoDeLaContraparte(r.documentoDeLaContraparte())
                .importe(Importes.dinero(r.monto(), r.moneda()))
                .estado(r.anulada() ? RenglonDelLibro.EstadoEnum.ANULADA : RenglonDelLibro.EstadoEnum.VIGENTE);
        if (r.iva() != null) {
            salida.iva(Importes.dinero(r.iva(), r.moneda()));
        }
        return salida;
    }
}
