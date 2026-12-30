package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.RenglonDeLibro;
import bo.aportaya.erp.infraestructura.LibrosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.YearMonth;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Libro de compras y de ventas de un mes. Entrega los datos que existen; el formato oficial no esta definido. */
@Service
public class ConsultarLibrosDeErp {

    private final Datos datos;
    private final LibrosRepositorio libros;
    private final int maximoDeRenglones;

    public ConsultarLibrosDeErp(
            Datos datos,
            LibrosRepositorio libros,
            @Value("${aportaya.erp.libros.maximo-de-renglones}") int maximoDeRenglones) {
        this.datos = datos;
        this.libros = libros;
        this.maximoDeRenglones = maximoDeRenglones;
    }

    @Transactional(readOnly = true)
    public Libro del(boolean compras, int anio, int mes, ContextoSesion ctx) {
        var periodo = YearMonth.of(anio, mes);
        var desde = periodo.atDay(1);
        var hasta = periodo.plusMonths(1).atDay(1);
        var filas = datos.conContexto(
                ctx,
                dsl -> compras
                        ? libros.compras(dsl, desde, hasta, maximoDeRenglones + 1)
                        : libros.ventas(dsl, desde, hasta, maximoDeRenglones + 1));
        var sinFecha = compras ? 0 : datos.conContexto(ctx, libros::ventasSinFecha);
        return new Libro(filas.stream().limit(maximoDeRenglones).toList(), filas.size() > maximoDeRenglones, sinFecha);
    }

    public record Libro(List<RenglonDeLibro> renglones, boolean truncado, int ventasSinFecha) {}
}
