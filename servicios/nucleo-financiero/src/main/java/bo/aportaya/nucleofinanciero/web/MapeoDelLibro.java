package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU192ControlarElLibro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.AsientoConLineas;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro;
import bo.aportaya.nucleofinanciero.web.generado.modelo.AsientoDelMayor;
import bo.aportaya.nucleofinanciero.web.generado.modelo.AsientoEnlazado;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ClaseDeOperacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ControlContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.GrupoPorRevisar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.LineaDelMayor;
import bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionCruzada;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionDelAsiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OperacionesCruzadas;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OrigenDeAsiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeAsientos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeMovimientosPorRevisar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SituacionContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SituacionDeAsiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TipoDeMovimiento;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TotalDeAsiento;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** El libro y su control, del caso de uso al contrato. Los importes viajan como cadena con su moneda (regla 91.1). */
final class MapeoDelLibro {

    private MapeoDelLibro() {}

    static PaginaDeAsientos pagina(ConsultarLibroDeAsientos.Pagina pagina) {
        var respuesta = new PaginaDeAsientos();
        respuesta.setItems(pagina.items().stream().map(MapeoDelLibro::asiento).toList());
        pagina.proximoAntesDeNumero().ifPresent(respuesta::setProximoAntesDeNumero);
        return respuesta;
    }

    static AsientoDelMayor asiento(AsientoConLineas x) {
        var a = x.asiento();
        var salida = new AsientoDelMayor();
        salida.setAsientoId(a.id());
        salida.setNumero(a.numero());
        salida.setFecha(a.fecha());
        salida.setGlosa(a.glosa());
        salida.setOrigenTipo(OrigenDeAsiento.fromValue(a.origenTipo()));
        salida.setOrigenId(a.origenId());
        a.grupoId().ifPresent(salida::setGrupoId);
        salida.setEstado(AsientoDelMayor.EstadoEnum.fromValue(a.estado()));
        salida.setSituacion(SituacionDeAsiento.fromValue(a.situacion().name()));
        a.reversaDe().ifPresent(salida::setReversaDe);
        a.reversadoPor().ifPresent(salida::setReversadoPor);
        a.operacion().map(MapeoDelLibro::operacion).ifPresent(salida::setOperacion);
        var totales = x.totales();
        if (totales.size() == 1) {
            // Con dos monedas no hay un total del asiento: sumarlas seria inventarlo (regla 91.1.2).
            salida.setMoneda(AsientoDelMayor.MonedaEnum.fromValue(totales.get(0).moneda()));
            salida.setTotalDebe(importe(totales.get(0).debe()));
            salida.setTotalHaber(importe(totales.get(0).haber()));
        }
        salida.setTotales(totales.stream().map(MapeoDelLibro::total).toList());
        salida.setCuadra(x.cuadra());
        salida.setLineas(x.lineas().stream()
                .map(l -> {
                    var linea = new LineaDelMayor();
                    linea.setCuentaCodigo(l.codigo());
                    linea.setCuentaNombre(l.nombre());
                    linea.setDebe(importe(l.debe()));
                    linea.setHaber(importe(l.haber()));
                    linea.setMoneda(LineaDelMayor.MonedaEnum.fromValue(l.moneda()));
                    l.auxiliarId().ifPresent(linea::setBilleteraId);
                    return linea;
                })
                .toList());
        return salida;
    }

    private static OperacionDelAsiento operacion(AsientoDelLibro.Operacion o) {
        var salida = new OperacionDelAsiento();
        salida.setClase(ClaseDeOperacion.fromValue(o.clase().name()));
        salida.setOperacionId(o.id());
        o.transaccionId().ifPresent(salida::setTransaccionId);
        o.tipo().map(TipoDeMovimiento::fromValue).ifPresent(salida::setTipoDeMovimiento);
        return salida;
    }

    private static TotalDeAsiento total(AsientoDelLibro.Total t) {
        var salida = new TotalDeAsiento();
        salida.setMoneda(TotalDeAsiento.MonedaEnum.fromValue(t.moneda()));
        salida.setDebe(importe(t.debe()));
        salida.setHaber(importe(t.haber()));
        return salida;
    }

    static OperacionContable operacion(CU192ControlarElLibro.Operacion o) {
        var salida = new OperacionContable();
        salida.setClase(ClaseDeOperacion.fromValue(o.clase().name()));
        salida.setOperacionId(o.id());
        salida.setSituacion(SituacionContable.fromValue(o.situacion().name()));
        o.asiento().map(MapeoDelLibro::enlace).ifPresent(salida::setAsiento);
        salida.setMovimientos(
                o.movimientos().stream().map(MapeoDelLibro::movimiento).toList());
        return salida;
    }

    static OperacionesCruzadas cruce(java.util.List<CU192ControlarElLibro.Operacion> operaciones) {
        var salida = new OperacionesCruzadas();
        salida.setItems(operaciones.stream()
                .map(o -> {
                    var item = new OperacionCruzada();
                    item.setOperacionId(o.id());
                    item.setSituacion(SituacionContable.fromValue(o.situacion().name()));
                    o.asiento().map(MapeoDelLibro::enlace).ifPresent(item::setAsiento);
                    return item;
                })
                .toList());
        return salida;
    }

    static ControlContable control(CU192ControlarElLibro.Resumen r) {
        var salida = new ControlContable();
        salida.setDesde(r.periodo().desde());
        salida.setHasta(r.periodo().hasta());
        salida.setMovimientosRevisados(r.movimientosRevisados());
        salida.setPorRevisar(r.porRevisar().stream()
                .map(g -> {
                    var grupo = new GrupoPorRevisar();
                    grupo.setTipo(TipoDeMovimiento.fromValue(g.tipo()));
                    grupo.setSituacion(SituacionContable.fromValue(g.situacion().name()));
                    grupo.setCantidad(g.cantidad());
                    grupo.setImporte(dinero(g.importe()));
                    return grupo;
                })
                .toList());
        salida.setAsientosRevisados(r.asientosRevisados());
        salida.setAsientosQueNoCuadran(r.asientosQueNoCuadran());
        return salida;
    }

    static PaginaDeMovimientosPorRevisar porRevisar(CU192ControlarElLibro.Pagina pagina) {
        var salida = new PaginaDeMovimientosPorRevisar();
        salida.setItems(pagina.items().stream().map(MapeoDelLibro::movimiento).toList());
        pagina.proximoAntesDeSecuencia().ifPresent(salida::setProximoAntesDeSecuencia);
        return salida;
    }

    private static MovimientoContable movimiento(MovimientoDelLibro m) {
        var salida = new MovimientoContable();
        salida.setTransaccionId(m.transaccionId());
        salida.setSecuencia(m.secuencia());
        salida.setTipo(TipoDeMovimiento.fromValue(m.tipo()));
        salida.setImporte(dinero(m.importe()));
        salida.setOcurridoEn(m.ocurridoEn());
        salida.setSituacion(SituacionContable.fromValue(m.situacion().name()));
        salida.setClase(ClaseDeOperacion.fromValue(m.clase().name()));
        salida.setOperacionId(m.operacionId());
        m.asiento().map(MapeoDelLibro::enlace).ifPresent(salida::setAsiento);
        return salida;
    }

    private static AsientoEnlazado enlace(MovimientoDelLibro.Asiento a) {
        var salida = new AsientoEnlazado();
        salida.setAsientoId(a.id());
        salida.setNumero(a.numero());
        return salida;
    }

    private static Dinero dinero(bo.aportaya.plataforma.dominio.Dinero d) {
        var salida = new Dinero();
        salida.setMonto(importe(d.monto()));
        salida.setMoneda(Dinero.MonedaEnum.fromValue(d.moneda().name()));
        return salida;
    }

    private static String importe(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}
