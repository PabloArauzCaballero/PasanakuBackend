package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-99 · R-TAR-31: a un proveedor de pago lo activa otra persona que quien lo dio de alta. Hasta entonces no se le manda
 * ningun cobro. Activar uno ya activo devuelve lo mismo y no escribe nada. La base lo exige tambien.
 */
@Service
public class CU99ActivarProveedor {

    private final Datos datos;
    private final ProveedorPagoRepositorio proveedores;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU99ActivarProveedor(Datos datos, ProveedorPagoRepositorio proveedores, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.proveedores = proveedores;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public CU99EnrutarProveedor.SalidaAlta activar(UUID proveedorId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var proveedor = proveedores
                    .bloquear(dsl, proveedorId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(99, 8), "Ese proveedor de pago no existe."));
            if (!proveedor.activo()) {
                UUID creador = proveedor
                        .creadoPor()
                        .orElseThrow(() -> new ErrorDeNegocio(
                                CodigoError.de(99, 8),
                                "No se sabe quien dio de alta a este proveedor: hay que darlo de alta de nuevo."));
                if (creador.equals(ctx.usuarioId())) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(99, 7), "Lo tiene que activar otra persona que quien lo dio de alta.");
                }
                proveedores.activar(
                        dsl, proveedorId, ctx.usuarioId(), reloj.ahora().atOffset(ZoneOffset.UTC));
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "aportes.proveedor_activado",
                                "proveedor_pago",
                                proveedorId,
                                Map.of(
                                        "codigo",
                                        proveedor.codigo(),
                                        "prioridad",
                                        Integer.toString(proveedor.prioridad())),
                                UUID.fromString(ctx.traza().id())));
            }
            return new CU99EnrutarProveedor.SalidaAlta(proveedorId, proveedor.codigo(), true);
        });
    }
}
