package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.RetencionConfirmada;
import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.DestinoPorConfirmar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaDestinoDeCompra;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaDestinoDeTransferencia;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaRetencion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Lo que la persona confirma con su segundo factor antes de mover saldo (3.0.0), y la retencion, que lo exige en una compra. */
abstract class RutasDeConfirmacion extends RutasDeRecargasDeLaBilletera implements BilleteraApi {

    private SesionDeLaPeticion sesionDeConfirmacion;
    private ObjectProvider<RetencionConfirmada> retenciones;
    private ObjectProvider<MovimientosDeLaBilletera> movimientosPorConfirmar;

    @Autowired
    void conConfirmaciones(
            SesionDeLaPeticion sesion,
            ObjectProvider<RetencionConfirmada> retenciones,
            ObjectProvider<MovimientosDeLaBilletera> movimientos) {
        this.sesionDeConfirmacion = sesion;
        this.retenciones = retenciones;
        this.movimientosPorConfirmar = movimientos;
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<DestinoPorConfirmar> consultarDestinoDeTransferencia(EntradaDestinoDeTransferencia cuerpo) {
        Traza.marcarCasoDeUso("CU-12", "destino");
        return movimientosPorConfirmar.getObject().destinoDeTransferencia(cuerpo, sesionDeConfirmacion.actual());
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<DestinoPorConfirmar> consultarDestinoDeCompra(EntradaDestinoDeCompra cuerpo) {
        Traza.marcarCasoDeUso("CU-13", cuerpo.getPublicacionId().toString());
        var respuesta = new DestinoPorConfirmar();
        respuesta.setDestinoDeConfirmacion(DestinoDeConfirmacion.deCompra(
                cuerpo.getPublicacionId(), Optional.ofNullable(cuerpo.getSocioComercialId())));
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaRetencion> retenerSaldo(UUID idempotencyKey, EntradaRetencion cuerpo) {
        Traza.marcarCasoDeUso("CU-13", cuerpo.getCuentaBilleteraId().toString());
        var salida = retenciones
                .getObject()
                .retener(
                        MapeoDeBilletera.entradaDeRetencion(cuerpo),
                        idempotencyKey.toString(),
                        Optional.ofNullable(cuerpo.getConfirmacionDeCompra())
                                .map(c -> new RetencionConfirmada.Compra(
                                        c.getPublicacionId(), c.getClaveDeCompra(), c.getEvidenciaMfa())),
                        Optional.ofNullable(cuerpo.getConfirmacionDeMercado()).map(c -> c.getEvidenciaMfa()),
                        sesionDeConfirmacion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeBilletera.retencion(salida));
    }
}
