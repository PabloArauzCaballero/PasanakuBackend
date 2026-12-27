package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDelPeriodoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que {@code erp} necesita del libro para cerrar un periodo (CU-100) y generar su estado financiero (CU-106), y que
 * antes leia de esta base (H4.S5.M1, regla 98.1.1). Agregados, no filas.
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_ERP} (o el propio backend) lo pide: la ruta lo exige con
 * {@code @Permiso} y esta clase lo vuelve a exigir por el rol del contexto (AP-CU100-08), como
 * {@link ReglasDeEjecucion} hace con entregas e inversiones.
 */
@Service
public class ConsultarLibroDelPeriodo {

    static final String SERVICIO_ERP = "SERVICIO_ERP";

    private final Datos datos;
    private final LibroDelPeriodoRepositorio libro;
    private final CuentaContableRepositorio plan;

    public ConsultarLibroDelPeriodo(Datos datos, LibroDelPeriodoRepositorio libro, CuentaContableRepositorio plan) {
        this.datos = datos;
        this.libro = libro;
        this.plan = plan;
    }

    @Transactional(readOnly = true)
    public Saldos saldos(UUID periodoId, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_ERP, CodigoError.de(100, 8));
        return datos.conContexto(
                ctx,
                dsl -> new Saldos(
                        periodoId,
                        libro.totales(dsl, periodoId).stream()
                                .map(t -> new Total(t.moneda(), t.debe(), t.haber()))
                                .toList(),
                        libro.saldos(dsl, periodoId).stream()
                                .map(x -> new Saldo(x.codigo(), x.tipo(), x.moneda(), x.saldo()))
                                .toList()));
    }

    @Transactional(readOnly = true)
    public List<Cuenta> cuentas(Collection<UUID> ids, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_ERP, CodigoError.de(100, 8));
        return datos.conContexto(ctx, dsl -> libro.cuentas(dsl, ids).stream()
                .map(c -> new Cuenta(c.id(), c.codigo(), c.esCuentaDeMovimiento()))
                .toList());
    }

    /** Las cuentas a las que se puede asentar una compra del ERP (R-CTB-23): egreso, de movimiento y en esa moneda. */
    @Transactional(readOnly = true)
    public List<CuentaDeGasto> cuentasDeGasto(Moneda moneda, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_ERP, CodigoError.de(100, 8));
        return datos.conContexto(ctx, dsl -> plan.gastosDeMovimiento(dsl, moneda.name()).stream()
                .map(g -> new CuentaDeGasto(g.id(), g.codigo(), g.nombre()))
                .toList());
    }

    public record CuentaDeGasto(UUID id, String codigo, String nombre) {}

    public record Saldos(UUID periodoId, List<Total> totales, List<Saldo> saldos) {}

    /** Debe y haber del periodo en UNA moneda. */
    public record Total(String moneda, BigDecimal debe, BigDecimal haber) {}

    /** Saldo de una cuenta, con el signo de su naturaleza, en su moneda. */
    public record Saldo(String codigo, String tipo, String moneda, BigDecimal saldo) {}

    public record Cuenta(UUID id, String codigo, boolean esCuentaDeMovimiento) {}
}
