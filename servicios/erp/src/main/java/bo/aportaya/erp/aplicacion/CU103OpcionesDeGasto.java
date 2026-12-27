package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.CentrosDeCostoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-103 · que centro y que cuenta de gasto se pueden elegir al cargar una compra. Las cuentas son del libro: si no contesta,
 * se dice y los centros van igual. Una factura sin cuenta se puede cargar; el libro usa la general.
 */
@Service
public class CU103OpcionesDeGasto {

    private static final String MONEDA = "BOB";

    private final Datos datos;
    private final CentrosDeCostoRepositorio centros;
    private final LibroContable libro;
    private final TransactionTemplate lectura;

    public CU103OpcionesDeGasto(
            Datos datos,
            CentrosDeCostoRepositorio centros,
            LibroContable libro,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.centros = centros;
        this.libro = libro;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
    }

    /** Sin transaccion abierta mientras se espera al libro. */
    public Opciones consultar(ContextoSesion ctx) {
        List<Opcion> activos = lectura.execute(t -> datos.conContexto(ctx, centros::activos)).stream()
                .map(c -> new Opcion(c.id(), c.codigo(), c.nombre()))
                .toList();
        var cuentas = libro.cuentasDeGasto(MONEDA);
        return new Opciones(
                activos,
                cuentas.orElse(List.of()).stream()
                        .map(c -> new Opcion(c.id(), c.codigo(), c.nombre()))
                        .toList(),
                cuentas.isPresent());
    }

    public record Opcion(UUID id, String codigo, String nombre) {}

    /** {@code cuentasDisponibles}: falso si el libro no contesto; no es lo mismo que no haber cuentas. */
    public record Opciones(List<Opcion> centros, List<Opcion> cuentas, boolean cuentasDisponibles) {}
}
