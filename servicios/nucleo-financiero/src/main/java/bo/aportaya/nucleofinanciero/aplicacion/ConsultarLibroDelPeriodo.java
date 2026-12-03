package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDelPeriodoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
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

    public ConsultarLibroDelPeriodo(Datos datos, LibroDelPeriodoRepositorio libro) {
        this.datos = datos;
        this.libro = libro;
    }

    @Transactional(readOnly = true)
    public Saldos saldos(UUID periodoId, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_ERP, CodigoError.de(100, 8));
        return datos.conContexto(
                ctx, dsl -> new Saldos(periodoId, libro.totales(dsl, periodoId), libro.saldos(dsl, periodoId)));
    }

    @Transactional(readOnly = true)
    public List<LibroDelPeriodoRepositorio.Cuenta> cuentas(Collection<UUID> ids, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_ERP, CodigoError.de(100, 8));
        return datos.conContexto(ctx, dsl -> libro.cuentas(dsl, ids));
    }

    public record Saldos(
            UUID periodoId,
            List<LibroDelPeriodoRepositorio.Total> totales,
            List<LibroDelPeriodoRepositorio.Saldo> saldos) {}
}
