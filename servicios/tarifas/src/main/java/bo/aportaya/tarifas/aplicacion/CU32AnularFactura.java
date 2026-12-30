package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.PedidoDeAnulacion;
import bo.aportaya.tarifas.infraestructura.PedidoDeAnulacionRepositorio;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-32 · pedir y resolver la anulacion de una factura: una persona la pide y OTRA la aprueba o la rechaza (R-TAR-33).
 *
 * <p>Aprobar <b>no</b> pasa la factura a ANULADA ni habla con el servicio de impuestos: como se registra la anulacion ante el
 * SIN no esta definido. Nace apagado.
 */
@Service
public class CU32AnularFactura {

    private static final CodigoError APAGADA = CodigoError.de(32, 7);
    private static final CodigoError NO_ANULABLE = CodigoError.de(32, 8);
    private static final CodigoError YA_HAY_UN_PEDIDO = CodigoError.de(32, 9);
    private static final CodigoError MISMA_PERSONA = CodigoError.de(32, 10);
    private static final CodigoError NO_RESOLUBLE = CodigoError.de(32, 11);
    private static final CodigoError REINTENTO_DISTINTO = CodigoError.de(32, 12);
    private static final int ULTIMOS = 50;

    public record Pedido(long numeroFactura, int sucursal, int puntoVenta, String motivo) {}

    public record Panorama(boolean habilitada, List<PedidoDeAnulacion> pedidos) {}

    private final Datos datos;
    private final PedidoDeAnulacionRepositorio pedidos;
    private final Reloj reloj;
    private final boolean habilitada;

    public CU32AnularFactura(
            Datos datos,
            PedidoDeAnulacionRepositorio pedidos,
            Reloj reloj,
            @Value("${aportaya.tarifas.anulacion-de-facturas-habilitada:false}") boolean habilitada) {
        this.datos = datos;
        this.pedidos = pedidos;
        this.reloj = reloj;
        this.habilitada = habilitada;
    }

    @Transactional(readOnly = true)
    public Panorama panorama(ContextoSesion ctx) {
        return conLaFactura(ctx, dsl -> new Panorama(habilitada, pedidos.ultimos(dsl, ULTIMOS)));
    }

    @Transactional
    public PedidoDeAnulacion pedir(Pedido pedido, UUID clave, ContextoSesion ctx) {
        exigirEncendida();
        String motivo = pedido.motivo().strip();
        return conLaFactura(ctx, dsl -> {
            var repetido = pedidos.porClave(dsl, clave);
            if (repetido.isPresent()) {
                return elMismo(repetido.get(), pedido, motivo, ctx);
            }
            UUID factura = pedidos.facturaValidada(dsl, pedido.numeroFactura(), pedido.sucursal(), pedido.puntoVenta())
                    .orElseThrow(() -> new ErrorDeNegocio(NO_ANULABLE, "No hay una factura validada con ese numero."));
            UUID id = UUID.randomUUID();
            if (pedidos.agregar(dsl, id, factura, motivo, ctx.usuarioId(), ahora(), clave)) {
                return pedidos.ver(dsl, id).orElseThrow();
            }
            // Entre la lectura y la escritura entro otro: el mismo pedido repetido, o el de otra persona.
            return pedidos.porClave(dsl, clave)
                    .map(otro -> elMismo(otro, pedido, motivo, ctx))
                    .orElseThrow(
                            () -> new ErrorDeNegocio(YA_HAY_UN_PEDIDO, "Esa factura ya tiene un pedido de anulacion."));
        });
    }

    @Transactional
    public PedidoDeAnulacion aprobar(UUID id, ContextoSesion ctx) {
        exigirEncendida();
        return conLaFactura(ctx, dsl -> resolver(dsl, id, PedidoDeAnulacion.APROBADA, null, ctx));
    }

    @Transactional
    public PedidoDeAnulacion rechazar(UUID id, String motivo, ContextoSesion ctx) {
        exigirEncendida();
        return conLaFactura(ctx, dsl -> resolver(dsl, id, PedidoDeAnulacion.RECHAZADA, motivo.strip(), ctx));
    }

    /** Quien lo pidio, para que la capa web lo compare con quien resuelve ({@code CuatroOjos}). */
    @Transactional(readOnly = true)
    public UUID pedidaPor(UUID id, ContextoSesion ctx) {
        return conLaFactura(ctx, dsl -> pedidos.ver(dsl, id)
                .orElseThrow(CU32AnularFactura::noResoluble)
                .pedidaPor());
    }

    private PedidoDeAnulacion resolver(DSLContext dsl, UUID id, String como, String motivo, ContextoSesion ctx) {
        var p = pedidos.verParaResolver(dsl, id).orElseThrow(CU32AnularFactura::noResoluble);
        if (p.laResolvio(ctx.usuarioId(), como)) {
            return p;
        }
        if (!PedidoDeAnulacion.PEDIDA.equals(p.estado())) {
            throw noResoluble();
        }
        if (ctx.esSistema() || p.laPidio(ctx.usuarioId())) {
            throw new ErrorDeNegocio(MISMA_PERSONA, "La anulacion la resuelve otra persona que quien la pidio.");
        }
        if (!pedidos.resolver(dsl, id, como, ctx.usuarioId(), motivo, ahora())) {
            throw noResoluble();
        }
        return pedidos.ver(dsl, id).orElseThrow();
    }

    /**
     * La factura es de su titular y las ajenas solo las ve el sistema (politicas de fila): quien llega aca ya paso por el
     * permiso en la capa web, de ella no sale ningun dato de la persona y {@code app.usuario_id} sigue siendo quien actua.
     */
    private <T> T conLaFactura(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> trabajo.apply(dsl)));
    }

    private void exigirEncendida() {
        if (!habilitada) {
            throw new ErrorDeNegocio(APAGADA, "La anulacion de facturas todavia no esta habilitada.");
        }
    }

    private java.time.OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static PedidoDeAnulacion elMismo(PedidoDeAnulacion previo, Pedido p, String motivo, ContextoSesion ctx) {
        var f = previo.factura();
        if (!previo.laPidio(ctx.usuarioId())
                || !previo.motivo().equals(motivo)
                || f.numero() != p.numeroFactura()
                || f.sucursal() != p.sucursal()
                || f.puntoVenta() != p.puntoVenta()) {
            throw new ErrorDeNegocio(REINTENTO_DISTINTO, "Esa clave ya identifica otro pedido.");
        }
        return previo;
    }

    private static ErrorDeNegocio noResoluble() {
        return new ErrorDeNegocio(NO_RESOLUBLE, "Ese pedido no existe o ya lo resolvio otra persona.");
    }
}
