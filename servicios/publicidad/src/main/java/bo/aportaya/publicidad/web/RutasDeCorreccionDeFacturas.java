package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU114CorregirFactura;
import bo.aportaya.publicidad.dominio.NotaDeCredito;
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
