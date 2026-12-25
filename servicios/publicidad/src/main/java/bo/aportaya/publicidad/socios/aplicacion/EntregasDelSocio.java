package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VentaDelSocio;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-167 · el negocio confirma una entrega desde su portal. Quien puede: ADMIN o VENTAS de ESE negocio, sobre una compra
 * de ESE negocio; se decide dentro de la transaccion que usa el codigo. Una compra ajena es 404, igual que inexistente.
 */
@Service
public class EntregasDelSocio {

    private final CU139ComprarAAliado compras;
    private final VentasDelSocio ventas;
    private final RolesDelSocio roles;

    public EntregasDelSocio(CU139ComprarAAliado compras, VentasDelSocio ventas, RolesDelSocio roles) {
        this.compras = compras;
        this.ventas = ventas;
        this.roles = roles;
    }

    public VentaDelSocio confirmar(UUID socioId, UUID compraId, String codigo, String clave, ContextoSesion ctx) {
        compras.confirmarEntrega(compraId, codigo, clave, ctx, (dsl, socioDeLaCompra) -> {
            roles.resolver(dsl, socioId, ctx, false);
            if (!socioDeLaCompra.equals(socioId)) {
                throw ErrorDeSocio.noEncontrado();
            }
            ventas.exigirEnSuSucursal(dsl, socioId, compraId, PermisoDelSocio.VENTAS_ENTREGAR, "AP-CU167-06", ctx);
        });
        return ventas.una(socioId, compraId, ctx);
    }
}
