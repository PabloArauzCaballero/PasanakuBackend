package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU245CerrarRestitucion.Pedido;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRestituciones.Fila;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRestituciones.Pagina;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Cuota;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Tipo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuotaDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaActoDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRestituciones;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Restitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TipoDeActoDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TipoDeMovimiento;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** CU-245 · de las restituciones al contrato y del contrato al pedido. No decide nada. */
final class MapeoDeRestituciones {

    private MapeoDeRestituciones() {}

    static Pedido pedido(UUID reversoId, UUID clave, EntradaActoDeRestitucion e) {
        List<CuotaDeRestitucion> cuotas = e.getCuotas() == null ? List.of() : e.getCuotas();
        return new Pedido(
                reversoId,
                Tipo.valueOf(e.getTipo().getValue()),
                Dinero.de(
                        e.getImporte().getMonto(),
                        Moneda.valueOf(e.getImporte().getMoneda().getValue())),
                e.getMotivo(),
                e.getComprobante(),
                Optional.ofNullable(e.getRecibidoEn()),
                Optional.ofNullable(e.getToleranciaDias()),
                Optional.ofNullable(e.getCorrigeId()),
                cuotas.stream()
                        .map(c -> new Cuota(c.getVenceEn(), new BigDecimal(c.getMonto())))
                        .toList(),
                clave.toString());
    }

    static PaginaDeRestituciones pagina(Pagina p) {
        var salida = new PaginaDeRestituciones();
        salida.setItems(p.items().stream().map(MapeoDeRestituciones::fila).toList());
        if (p.hayMas()) {
            var ultima = p.items().getLast().restitucion();
            salida.setProximoDespuesDe(ultima.desde());
            salida.setProximoDespuesDeId(ultima.reversoId());
        }
        return salida;
    }

    private static Restitucion fila(Fila f) {
        var r = f.restitucion();
        var salida = new Restitucion();
        salida.setReversoId(r.reversoId());
        salida.setTransaccionOriginalId(r.transaccionOriginalId());
        salida.setTipoDeTransaccion(TipoDeMovimiento.fromValue(r.tipoDeTransaccion()));
        salida.setMotivo(r.motivo());
        salida.setImporte(MapeoDeBilletera.dinero(r.monto()));
        salida.setFalta(MapeoDeBilletera.dinero(r.falta()));
        salida.setDesde(r.desde());
        salida.setCerrada(r.cerrada());
        salida.setAcuerdoAlDia(r.acuerdoAlDia());
        salida.setSePuedeCobrar(f.sePuedeCobrar());
        salida.setSePuedeAsumir(f.sePuedeAsumir());
        salida.setActos(f.actos().stream().map(MapeoDeRestituciones::acto).toList());
        return salida;
    }

    static bo.aportaya.nucleofinanciero.web.generado.modelo.ActoDeRestitucion acto(ActoDeRestitucion a) {
        var salida = new bo.aportaya.nucleofinanciero.web.generado.modelo.ActoDeRestitucion();
        salida.setId(a.id());
        salida.setTipo(TipoDeActoDeRestitucion.fromValue(a.tipo().name()));
        salida.setImporte(MapeoDeBilletera.dinero(a.monto()));
        salida.setMotivo(a.motivo());
        salida.setComprobante(a.comprobante());
        a.recibidoEn().ifPresent(salida::setRecibidoEn);
        a.toleranciaDias().ifPresent(salida::setToleranciaDias);
        a.corrigeId().ifPresent(salida::setCorrigeId);
        salida.setEstado(bo.aportaya.nucleofinanciero.web.generado.modelo.ActoDeRestitucion.EstadoEnum.fromValue(
                a.estado().name()));
        salida.setSolicitadoPor(a.solicitadoPor());
        salida.setSolicitadoEn(a.solicitadoEn());
        a.resueltoPor().ifPresent(salida::setResueltoPor);
        a.resueltoEn().ifPresent(salida::setResueltoEn);
        a.motivoRechazo().ifPresent(salida::setMotivoRechazo);
        a.asientoId().ifPresent(salida::setAsientoId);
        salida.setCuotas(a.cuotas().stream()
                .map(c -> {
                    var cuota = new CuotaDeRestitucion();
                    cuota.setVenceEn(c.venceEn());
                    cuota.setMonto(c.monto().toPlainString());
                    return cuota;
                })
                .toList());
        return salida;
    }
}
