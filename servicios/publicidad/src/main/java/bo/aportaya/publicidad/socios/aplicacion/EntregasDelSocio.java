package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.socios.dominio.VentaDelSocio;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-167 · el negocio confirma una entrega desde su portal. Quien puede lo decide {@link AutorizacionDeEntrega} dentro
 * de la transaccion que usa el codigo. Una compra de otro negocio es 404, igual que una que no existe.
 */
@Service
public class EntregasDelSocio {

    private final CU139ComprarAAliado compras;
    private final VentasDelSocio ventas;

    public EntregasDelSocio(CU139ComprarAAliado compras, VentasDelSocio ventas) {
        this.compras = compras;
        this.ventas = ventas;
    }

    public VentaDelSocio confirmar(UUID socioId, UUID compraId, String codigo, String clave, ContextoSesion ctx) {
        compras.confirmarEntrega(socioId, compraId, codigo, clave, ctx);
        return ventas.una(socioId, compraId, ctx);
    }
}
