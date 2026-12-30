package bo.aportaya.tarifas.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.seguridad.ActorAutenticado;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.tarifas.aplicacion.CU32AnularFactura;
import bo.aportaya.tarifas.dominio.PedidoDeAnulacion;
import bo.aportaya.tarifas.web.generado.modelo.EntradaPedidoAnulacion;
import bo.aportaya.tarifas.web.generado.modelo.PedidoAnulacion;
import bo.aportaya.tarifas.web.generado.modelo.PedidosAnulacion;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * CU-32 en el borde: {@code /facturas/anulaciones}. El {@code @Permiso} vive en {@link FacturasController}. Quien pide y
 * quien resuelve salen de su token.
 */
@Component
class AnulacionesWeb {

    private static final CodigoError MISMA_PERSONA = CodigoError.de(32, 10);

    private final CU32AnularFactura anular;
    private final SesionDeLaPeticion sesion;
    private final CuatroOjos cuatroOjos;

    AnulacionesWeb(CU32AnularFactura anular, SesionDeLaPeticion sesion, CuatroOjos cuatroOjos) {
        this.anular = anular;
        this.sesion = sesion;
        this.cuatroOjos = cuatroOjos;
    }

    PedidosAnulacion panorama() {
        Traza.marcarCasoDeUso("CU-32", "anulaciones");
        var ctx = sesion.actual();
        var p = anular.panorama(ctx);
        var r = new PedidosAnulacion();
        r.setHabilitada(p.habilitada());
        r.setPedidos(p.pedidos().stream().map(x -> contrato(x, ctx.usuarioId())).toList());
        return r;
    }

    PedidoAnulacion pedir(UUID idDelReintento, EntradaPedidoAnulacion c) {
        Traza.marcarCasoDeUso("CU-32", idDelReintento.toString());
        cuatroOjos.actor();
        var ctx = sesion.actual();
        var pedido =
                new CU32AnularFactura.Pedido(c.getNumeroFactura(), c.getSucursal(), c.getPuntoVenta(), c.getMotivo());
        return contrato(anular.pedir(pedido, idDelReintento, ctx), ctx.usuarioId());
    }

    PedidoAnulacion aprobar(UUID id) {
        var ctx = segundaFirma(id);
        return contrato(anular.aprobar(id, ctx), ctx.usuarioId());
    }

    PedidoAnulacion rechazar(UUID id, String motivo) {
        var ctx = segundaFirma(id);
        return contrato(anular.rechazar(id, motivo, ctx), ctx.usuarioId());
    }

    private ContextoSesion segundaFirma(UUID id) {
        Traza.marcarCasoDeUso("CU-32", id.toString());
        var ctx = sesion.actual();
        cuatroOjos.segundaFirma(ActorAutenticado.registrado(anular.pedidaPor(id, ctx), null), MISMA_PERSONA);
        return ctx;
    }

    private static PedidoAnulacion contrato(PedidoDeAnulacion p, UUID quienMira) {
        var r = new PedidoAnulacion();
        r.setId(p.id());
        r.setNumeroFactura(p.factura().numero());
        r.setSucursal(p.factura().sucursal());
        r.setPuntoVenta(p.factura().puntoVenta());
        r.setEmitidaEn(p.factura().emitidaEn());
        r.setMonto(MapeoDeTarifas.dinero(Dinero.de(
                p.factura().monto().toPlainString(), Moneda.valueOf(p.factura().moneda()))));
        r.setMotivo(p.motivo());
        r.setEstado(PedidoAnulacion.EstadoEnum.fromValue(p.estado()));
        r.setPedidaEn(p.pedidaEn());
        r.setLaPediVos(p.laPidio(quienMira));
        r.setResueltaEn(p.resueltaEn().orElse(null));
        r.setMotivoRechazo(p.motivoRechazo().orElse(null));
        return r;
    }
}
