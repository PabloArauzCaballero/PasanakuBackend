package bo.aportaya.erp.web;

import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU103AprobarFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.ConsultarFlujoDeCaja;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.web.generado.modelo.FlujoDeCaja;
import bo.aportaya.erp.web.generado.modelo.MesPrevisto;
import bo.aportaya.erp.web.generado.modelo.MesRealizado;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** Flujo de caja. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class FlujoDeCajaController extends CruceBancarioController {

    private ObjectProvider<ConsultarFlujoDeCaja> flujo;
    private final SesionDeLaPeticion sesion;

    protected FlujoDeCajaController(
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
    void conFlujo(ObjectProvider<ConsultarFlujoDeCaja> flujo) {
        this.flujo = flujo;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_REPORTES")
    public ResponseEntity<FlujoDeCaja> consultarFlujoDeCaja(String moneda) {
        Traza.marcarCasoDeUso("CU-106", "flujo-de-caja");
        var salida = flujo.getObject().de(moneda, sesion.actual());
        var f = salida.flujo();
        return ResponseEntity.ok(new FlujoDeCaja()
                .fecha(salida.hoy())
                .saldoHoySegunMayor(Importes.dinero(salida.saldoHoy(), moneda))
                .vencidoPorCobrar(Importes.dinero(f.vencido().porCobrar(), moneda))
                .vencidoPorPagar(Importes.dinero(f.vencido().porPagar(), moneda))
                .realizado(f.realizado().stream()
                        .map(r -> new MesRealizado()
                                .mes(r.mes().toString())
                                .ingresos(Importes.dinero(r.ingresos(), moneda))
                                .egresos(Importes.dinero(r.egresos(), moneda)))
                        .toList())
                .previsto(f.previsto().stream()
                        .map(p -> new MesPrevisto()
                                .mes(p.mes().toString())
                                .porCobrar(Importes.dinero(p.porCobrar(), moneda))
                                .porPagar(Importes.dinero(p.porPagar(), moneda))
                                .saldoProyectado(Importes.dinero(p.saldoProyectado(), moneda)))
                        .toList()));
    }
}
