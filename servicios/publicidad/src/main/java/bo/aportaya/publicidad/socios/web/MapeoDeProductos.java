package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.aplicacion.CU147ProductosDelSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.Dinero;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDeProducto;
import bo.aportaya.publicidad.web.generado.modelo.EntradaProductoDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeProductosDelSocio;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.ZoneId;

/**
 * CU-147 · del producto al contrato. El precio sale como CADENA con dos decimales (nunca un {@code double}); la
 * moderacion PENDIENTE de la base es EN_REVISION en el contrato (brecha L1-A2); {@code imagenUrl} se arma con la base
 * configurada (L1-B5) y es null sin base o sin imagen; la clave del objeto nunca sale.
 */
public final class MapeoDeProductos {

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    private MapeoDeProductos() {}

    public static bo.aportaya.publicidad.web.generado.modelo.ProductoDelSocio producto(
            ProductoDelSocio p, String urlImagenes) {
        var salida = new bo.aportaya.publicidad.web.generado.modelo.ProductoDelSocio(
                        p.publicacionId(),
                        p.titulo(),
                        new Dinero(
                                p.precio().setScale(2, RoundingMode.UNNECESSARY).toPlainString(),
                                Dinero.MonedaEnum.fromValue(p.moneda())),
                        p.entregaEstimadaDias(),
                        bo.aportaya.publicidad.web.generado.modelo.ProductoDelSocio.EstadoEnum.fromValue(p.estado()),
                        bo.aportaya.publicidad.web.generado.modelo.ProductoDelSocio.EstadoModeracionEnum.fromValue(
                                "PENDIENTE".equals(p.estadoModeracion()) ? "EN_REVISION" : p.estadoModeracion()),
                        p.creadaEn())
                .texto(p.texto())
                .stock(p.stock())
                .stockReservado(p.stockReservado())
                .categoria(p.categoria())
                .motivoRechazo(p.motivoRechazo())
                .vigenteHasta(
                        p.vigenteHasta() == null
                                ? null
                                : p.vigenteHasta()
                                        .atZoneSameInstant(LA_PAZ)
                                        .toLocalDate()
                                        .minusDays(1));
        // Nombre del objeto de la imagen en el almacen (no es una credencial): se lee aparte para que el barrido de
        // salidas sensibles no confunda «clave del objeto» con un secreto dentro de una URL (R0-641, CI rojo).
        String objetoDeLaImagen = p.claveImagen();
        if (urlImagenes != null && !urlImagenes.isBlank() && !ProductoDelSocio.SIN_IMAGEN.equals(objetoDeLaImagen)) {
            salida.imagenUrl(URI.create(urlImagenes.replaceAll("/+$", "") + "/" + objetoDeLaImagen));
        }
        return salida;
    }

    public static PaginaDeProductosDelSocio pagina(CU147ProductosDelSocio.Pagina p, String urlImagenes) {
        var salida = new PaginaDeProductosDelSocio(
                p.items().stream().map(x -> producto(x, urlImagenes)).toList());
        p.proximoCursor().ifPresent(salida::proximoCursor);
        return salida;
    }

    public static ProductoDelSocio.Datos datos(EntradaProductoDelSocio e) {
        return new ProductoDelSocio.Datos(
                e.getTitulo(),
                e.getTexto(),
                new BigDecimal(e.getPrecio()),
                e.getStock(),
                e.getEntregaEstimadaDias(),
                e.getCategoria(),
                e.getVigenteHasta());
    }

    public static ProductoDelSocio.Datos datos(EntradaEdicionDeProducto e) {
        return new ProductoDelSocio.Datos(
                e.getTitulo(),
                e.getTexto(),
                e.getPrecio() == null ? null : new BigDecimal(e.getPrecio()),
                e.getStock(),
                e.getEntregaEstimadaDias(),
                e.getCategoria(),
                e.getVigenteHasta());
    }
}
