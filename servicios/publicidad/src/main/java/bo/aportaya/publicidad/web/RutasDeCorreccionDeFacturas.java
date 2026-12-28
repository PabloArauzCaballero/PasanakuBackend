package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU114CorregirFactura;
import bo.aportaya.publicidad.dominio.NotaDeCredito;
import bo.aportaya.publicidad.web.generado.modelo.FacturaDePublicidad;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeFacturas;
import bo.aportaya.publicidad.web.generado.modelo.ResolverCorreccionDeFacturaRequest;
import bo.aportaya.publicidad.web.generado.modelo.SolicitarCorreccionDeFacturaRequest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-114 · la correccion de una factura, con el mismo permiso que la liquidacion y dos personas. */
abstract class RutasDeCorreccionDeFacturas extends RutasDeLaEntregaYLaLiquidacion {

    private SesionDeLaPeticion sesionDeCorreccion;
    private CU114CorregirFactura correccion;

    @Autowired
    void conCorreccion(SesionDeLaPeticion sesion, CU114CorregirFactura correccion) {
        this.sesionDeCorreccion = sesion;
        this.correccion = correccion;
    }

    @Override
    @Permiso("PUBLICIDAD_LIQUIDAR")
    public ResponseEntity<PaginaDeFacturas> listarFacturasDePublicidad(Integer limite, UUID despuesDe) {
        Traza.marcarCasoDeUso("CU-114", "facturas");
        var yo = sesionDeCorreccion.actual();
        var filas = correccion.facturas(despuesDe, limite + 1, yo);
        var pagina = new PaginaDeFacturas();
        pagina.setAprobacionHabilitada(correccion.aprobacionHabilitada());
        var visibles = filas.size() > limite ? filas.subList(0, limite) : filas;
        pagina.setItems(visibles.stream()
                .map(f -> {
                    var vista = new FacturaDePublicidad();
                    vista.setFacturaPublicidadId(f.id());
                    vista.setRazonSocial(f.razonSocial());
                    vista.setPeriodo(f.periodo());
                    vista.setMontoTotal(f.monto().toPlainString());
                    vista.setMoneda(f.moneda());
                    vista.setGeneradaEn(f.generadaEn());
                    vista.setConCobros(f.conCobros());
                    vista.setAcreditada(f.acreditada());
                    if (f.nota() != null) {
                        vista.setCorreccion(vista(f.nota()));
                        vista.setMotivo(f.nota().motivo());
                        vista.setPedidaPorMi(f.nota().solicitadaPor().equals(yo.usuarioId()));
                    }
                    return vista;
                })
                .toList());
        if (filas.size() > limite) {
            pagina.setSiguiente(visibles.get(limite - 1).id());
        }
        return ResponseEntity.ok(pagina);
    }

    @Override
    @Permiso("PUBLICIDAD_LIQUIDAR")
    public ResponseEntity<bo.aportaya.publicidad.web.generado.modelo.NotaDeCredito> solicitarCorreccionDeFactura(
            UUID facturaId, UUID idempotencyKey, SolicitarCorreccionDeFacturaRequest cuerpo) {
        Traza.marcarCasoDeUso("CU-114", facturaId.toString());
        var nota = correccion.solicitar(facturaId, cuerpo.getMotivo(), sesionDeCorreccion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(vista(nota));
    }

    @Override
    @Permiso("PUBLICIDAD_LIQUIDAR")
    public ResponseEntity<bo.aportaya.publicidad.web.generado.modelo.NotaDeCredito> resolverCorreccionDeFactura(
            UUID notaId, UUID idempotencyKey, ResolverCorreccionDeFacturaRequest cuerpo) {
        Traza.marcarCasoDeUso("CU-114", notaId.toString());
        var nota = correccion.resolver(notaId, cuerpo.getAprobar(), sesionDeCorreccion.actual());
        return ResponseEntity.ok(vista(nota));
    }

    private static bo.aportaya.publicidad.web.generado.modelo.NotaDeCredito vista(NotaDeCredito nota) {
        var vista = new bo.aportaya.publicidad.web.generado.modelo.NotaDeCredito();
        vista.setNotaId(nota.id());
        vista.setFacturaPublicidadId(nota.facturaId());
        vista.setMonto(nota.monto().toPlainString());
        vista.setMoneda(nota.moneda());
        vista.setEstado(bo.aportaya.publicidad.web.generado.modelo.NotaDeCredito.EstadoEnum.fromValue(nota.estado()));
        return vista;
    }
}
