package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.ProveedorQueEspera;
import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.aportes.infraestructura.ProveedoresPorActivarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-99 · R-TAR-34: a un proveedor de pago lo activa otra persona que quien lo dio de alta. Hasta entonces no se le manda
 * ningun cobro. Activar uno ya activo devuelve lo mismo y no escribe nada. La base lo exige tambien.
 */
@Service
public class CU99ActivarProveedor {

    private final Datos datos;
    private final ProveedorPagoRepositorio proveedores;
    private final ProveedoresPorActivarRepositorio pendientes;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU99ActivarProveedor(
            Datos datos,
            ProveedorPagoRepositorio proveedores,
            ProveedoresPorActivarRepositorio pendientes,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.proveedores = proveedores;
        this.pendientes = pendientes;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public CU99EnrutarProveedor.SalidaAlta activar(UUID proveedorId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var proveedor = proveedores
                    .bloquear(dsl, proveedorId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(99, 9), "Ese proveedor de pago no existe."));
            if (!proveedor.activo()) {
                exigirQuePuedaDecidir(proveedor, ctx);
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

    /**
     * Lo rechaza la segunda persona, o lo retira quien lo dio de alta. Repetirlo la misma persona devuelve lo mismo y no
     * escribe nada.
     */
    @Transactional
    public CU99EnrutarProveedor.SalidaAlta rechazar(UUID proveedorId, String motivo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var proveedor = proveedores
                    .bloquear(dsl, proveedorId)
                    .filter(p -> !p.activo())
                    .orElseThrow(CU99ActivarProveedor::noEspera);
            if (!proveedor.rechazadoPor().filter(ctx.usuarioId()::equals).isPresent()) {
                exigirConAutor(proveedor);
                if (proveedor.rechazadoPor().isPresent()) {
                    throw noEspera();
                }
                pendientes.rechazar(
                        dsl,
                        proveedorId,
                        ctx.usuarioId(),
                        TextoSinDatosPersonales.de(motivo),
                        reloj.ahora().atOffset(ZoneOffset.UTC));
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "aportes.proveedor_rechazado",
                                "proveedor_pago",
                                proveedorId,
                                Map.of("codigo", proveedor.codigo()),
                                UUID.fromString(ctx.traza().id())));
            }
            return new CU99EnrutarProveedor.SalidaAlta(proveedorId, proveedor.codigo(), false);
        });
    }

    @Transactional(readOnly = true)
    public List<ProveedorQueEspera> pendientes(
            OffsetDateTime despuesDe, UUID despuesDeId, int cuantos, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> pendientes.pendientes(dsl, despuesDe, despuesDeId, cuantos));
    }

    private static void exigirQuePuedaDecidir(ProveedorPagoRepositorio.ParaActivar proveedor, ContextoSesion ctx) {
        if (exigirConAutor(proveedor).equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(CodigoError.de(99, 8), "Lo decide otra persona que quien lo dio de alta.");
        }
        if (proveedor.rechazadoPor().isPresent()) {
            throw noEspera();
        }
    }

    private static UUID exigirConAutor(ProveedorPagoRepositorio.ParaActivar proveedor) {
        return proveedor
                .creadoPor()
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(99, 9),
                        "No se sabe quien dio de alta a este proveedor: hay que darlo de alta de nuevo."));
    }

    private static ErrorDeNegocio noEspera() {
        return new ErrorDeNegocio(CodigoError.de(99, 9), "Ese proveedor de pago ya no espera una decision.");
    }
}
