package bo.aportaya.erp.web;

import static bo.aportaya.erp.web.PermisosDeContabilidad.REPORTES;

import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU103AprobarFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.aplicacion.CruceConElBanco;
import bo.aportaya.erp.web.generado.modelo.CruceDelExtracto;
import bo.aportaya.erp.web.generado.modelo.EntradaExtractoDeEmpresa;
import bo.aportaya.erp.web.generado.modelo.ExtractoDeEmpresa;
import bo.aportaya.erp.web.generado.modelo.ExtractosDeEmpresa;
import bo.aportaya.erp.web.generado.modelo.LineaCruzada;
import bo.aportaya.erp.web.generado.modelo.MovimientoSinLinea;
import bo.aportaya.erp.web.generado.modelo.PropuestaDeCruce;
import bo.aportaya.erp.web.generado.modelo.SalidaExtractoDeEmpresa;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Cruce con el banco de la empresa. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class CruceBancarioController extends LibrosController {

    private ObjectProvider<CruceConElBanco> cruce;
    private final SesionDeLaPeticion sesion;

    protected CruceBancarioController(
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
    void conCruce(ObjectProvider<CruceConElBanco> cruce) {
        this.cruce = cruce;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_EXTRACTO")
    public ResponseEntity<SalidaExtractoDeEmpresa> cargarExtractoDeEmpresa(
            UUID idempotencyKey, EntradaExtractoDeEmpresa cuerpo) {
        Traza.marcarCasoDeUso("CU-106", "extracto-de-empresa");
        var cargado = cruce.getObject().cargar(cuerpo.getMoneda().getValue(), cuerpo.getContenido(), sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new SalidaExtractoDeEmpresa()
                        .extractoId(cargado.extractoId())
                        .lineas(cargado.lineas()));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_EXTRACTO")
    @PermisoAlternativo({REPORTES})
    public ResponseEntity<ExtractosDeEmpresa> listarExtractosDeEmpresa() {
        Traza.marcarCasoDeUso("CU-106", "extractos-de-empresa");
        return ResponseEntity.ok(new ExtractosDeEmpresa()
                .items(cruce.getObject().cargados(sesion.actual()).stream()
                        .map(e -> new ExtractoDeEmpresa()
                                .extractoId(e.id())
                                .moneda(e.moneda())
                                .desde(e.desde())
                                .hasta(e.hasta())
                                .lineas(e.lineas())
                                .cargadoEn(e.cargadoEn()))
                        .toList()));
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_EXTRACTO")
    @PermisoAlternativo({REPORTES})
    public ResponseEntity<CruceDelExtracto> consultarCruceDelExtracto(UUID extractoId) {
        Traza.marcarCasoDeUso("CU-106", extractoId.toString());
        var salida = cruce.getObject().cruce(extractoId, sesion.actual());
        var moneda = salida.extracto().moneda();
        return ResponseEntity.ok(new CruceDelExtracto()
                .saldoInicialSegunMayor(Importes.dinero(salida.saldoInicial(), moneda))
                .saldoFinalSegunMayor(Importes.dinero(salida.saldoFinal(), moneda))
                .lineas(salida.resultado().lineas().stream()
                        .map(c -> new LineaCruzada()
                                .orden(c.linea().orden())
                                .fecha(c.linea().fecha())
                                .referencia(c.linea().referencia())
                                .descripcion(c.linea().descripcion())
                                .sentido(LineaCruzada.SentidoEnum.fromValue(
                                        c.linea().sentido()))
                                .importe(Importes.dinero(c.linea().monto(), moneda))
                                .situacion(LineaCruzada.SituacionEnum.fromValue(c.situacion()))
                                .propuestas(c.propuestas().stream()
                                        .map(p -> new PropuestaDeCruce()
                                                .origen(PropuestaDeCruce.OrigenEnum.fromValue(
                                                        p.candidato().origen()))
                                                .id(p.candidato().id())
                                                .fecha(p.candidato().fecha())
                                                .coincideReferencia(p.coincideReferencia()))
                                        .toList()))
                        .toList())
                .movimientosSinLinea(salida.resultado().delMayorSinLinea().stream()
                        .map(m -> new MovimientoSinLinea()
                                .asientoId(m.id())
                                .fecha(m.fecha())
                                .sentido(MovimientoSinLinea.SentidoEnum.fromValue(m.sentido()))
                                .importe(Importes.dinero(m.monto(), moneda)))
                        .toList()));
    }
}
