package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores.Fila;
import bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores.Operacion;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor;
import bo.aportaya.notificaciones.web.generado.modelo.CambioDeProveedor;
import bo.aportaya.notificaciones.web.generado.modelo.CostoDeMensajeria;
import bo.aportaya.notificaciones.web.generado.modelo.OperacionDeProveedor;
import bo.aportaya.notificaciones.web.generado.modelo.OperacionDeProveedores;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/** E6 · De la operación y el gobierno de proveedores al contrato. Lo que no se midió sale ausente. */
final class MapeoDeProveedores {

    private static final int VENTANA_HORAS = 24;

    private MapeoDeProveedores() {}

    static OperacionDeProveedores operacion(Operacion o) {
        return new OperacionDeProveedores(
                        o.metricasDisponibles(),
                        VENTANA_HORAS,
                        o.consumoDesde(),
                        o.filas().stream().map(MapeoDeProveedores::fila).toList())
                .tablerosUrl(o.tableros().orElse(null));
    }

    private static OperacionDeProveedor fila(Fila f) {
        return new OperacionDeProveedor(
                        f.proveedorId(),
                        OperacionDeProveedor.AdaptadorEnum.fromValue(
                                f.adaptador().name()),
                        f.adaptador().real(),
                        f.encendido(),
                        OperacionDeProveedor.EncendidoPorEnum.fromValue(
                                f.encendidoPor().name()),
                        f.sePuedeEncender(),
                        f.consumo().envios(),
                        f.consumo().fallidos(),
                        f.consumo().costos().stream()
                                .map(c -> new CostoDeMensajeria(
                                        c.monto()
                                                .setScale(4, RoundingMode.UNNECESSARY)
                                                .toPlainString(),
                                        c.moneda()))
                                .toList())
                .latenciaP95Ms(f.medicion().latenciaP95Ms().orElse(null))
                .errorPorcentaje(f.medicion()
                        .errorPorcentaje()
                        .map(BigDecimal::toPlainString)
                        .orElse(null));
    }

    static CambioDeProveedor cambio(GobiernoDeProveedor.Cambio c, UUID quienConsulta) {
        return new CambioDeProveedor(
                        c.id(),
                        c.proveedorId(),
                        c.proveedorCodigo(),
                        c.proveedorNombre(),
                        CambioDeProveedor.AccionEnum.fromValue(c.accion().name()),
                        c.motivo(),
                        CambioDeProveedor.EstadoEnum.fromValue(c.estado().name()),
                        c.propuestoEn(),
                        quienConsulta.equals(c.propuestoPor()))
                .prioridadAnterior(c.prioridadNueva() == null ? null : c.prioridadAnterior())
                .prioridadNueva(c.prioridadNueva())
                .revisadoEn(c.revisadoEn())
                .motivoRechazo(c.motivoRechazo());
    }
}
