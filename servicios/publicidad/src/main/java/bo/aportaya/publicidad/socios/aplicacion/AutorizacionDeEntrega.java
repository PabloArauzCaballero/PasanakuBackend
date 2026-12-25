package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-167 · quien puede confirmar la entrega de UNA compra: la misma regla en las dos rutas. Exige {@code VENTAS_ENTREGAR}
 * en el negocio que vendio (403 AP-CU167-06) y que la sucursal de la compra le toque (si no, 404, como si no existiera).
 * Una compra sin sucursal la entrega solo quien tiene todas.
 */
@Component
public class AutorizacionDeEntrega {

    private final RolesDelSocio roles;

    public AutorizacionDeEntrega(RolesDelSocio roles) {
        this.roles = roles;
    }

    public void exigir(DSLContext dsl, Compra compra, ContextoSesion ctx) {
        var acceso = roles.exigir(dsl, compra.socioId(), ctx, false, PermisoDelSocio.VENTAS_ENTREGAR, "AP-CU167-06");
        boolean leToca = compra.sucursalId().map(acceso::alcanza).orElse(acceso.todasLasSucursales());
        if (!leToca) {
            throw ErrorDeSocio.noEncontrado();
        }
    }
}
