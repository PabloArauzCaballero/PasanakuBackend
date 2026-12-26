package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.aplicacion.VentasDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.Dinero;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeVentasDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.VentaDelSocio;
import java.math.RoundingMode;

/** CU-148 (lado publicidad) · ventas al contrato: monto como cadena con dos decimales; el comprador sin datos suyos. */
public final class MapeoDeVentas {

    /** Brecha L1-B9: publicidad no tiene el nombre del comprador; nunca se muestra contacto ni documento. */
    public static final String COMPRADOR = "Cliente de AportaYa";

    private MapeoDeVentas() {}

    public static PaginaDeVentasDelSocio pagina(VentasDelSocio.Pagina p) {
        var salida = new PaginaDeVentasDelSocio(
                p.items().stream().map(MapeoDeVentas::venta).toList());
        p.proximoCursor().ifPresent(salida::proximoCursor);
        return salida;
    }

    static VentaDelSocio venta(bo.aportaya.publicidad.socios.dominio.VentaDelSocio v) {
        return new VentaDelSocio(
                        v.compraId(),
                        v.publicacionId(),
                        v.titulo(),
                        COMPRADOR,
                        new Dinero(
                                v.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString(),
                                Dinero.MonedaEnum.fromValue(v.moneda())),
                        VentaDelSocio.EstadoEnum.fromValue(v.estado()),
                        v.creadaEn())
                .venceEn(v.venceEn())
                .entregadaEn(v.entregadaEn())
                .sucursal(v.sucursal())
                .pagoRevertidoEn(v.pagoRevertidoEn());
    }
}
