package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CU-139 · lo que pasa con una compra despues de retenerse (CORR-C H5): el aliado confirma la entrega y se le paga, la
 * persona cancela, o la retencion se libera sola. Parte de {@link CU139ComprarAAliado}, separada por tamano.
 *
 * <p><b>Carrera confirmar vs vencer</b> (REV-C R-C-04a): primero la compra pasa a ENTREGA_CONFIRMADA, despues nucleo
 * marca la retencion para que no venza, y recien despues paga. Si el vencimiento gano, nucleo responde YA_CERRADA: la
 * compra queda LIBERADA con el stock devuelto una vez y el aliado ve AP-CU139-07.
 */
final class EntregaDeCompra {

    private static final Logger BITACORA = LoggerFactory.getLogger(EntregaDeCompra.class);
    static final String ENTREGA = "ENTREGA";
    static final String CANCELACION = "CANCELACION";

    private final CU139ComprarAAliado cu;
    private final CompraAAliadoRepositorio compras;
    private final BilleteraDeCompras billetera;

    EntregaDeCompra(CU139ComprarAAliado cu, CompraAAliadoRepositorio compras, BilleteraDeCompras billetera) {
        this.cu = cu;
        this.compras = compras;
        this.billetera = billetera;
    }

    Compra confirmar(UUID compraId, String clave, ContextoSesion ctx) {
        Compra compra = cu.enTransaccion(ctx, dsl -> {
            Compra c = visibleParaElAliado(dsl, compraId, ctx);
            exigirOperacion(dsl, c, ENTREGA, clave);
            if ("RETENIDA".equals(c.estado())) {
                compras.cerrar(
                        dsl, c.id(), List.of("RETENIDA"), "ENTREGA_CONFIRMADA", Optional.empty(), false, cu.ahora());
            }
            return compras.ver(dsl, c.id()).orElseThrow();
        });
        return pagarSiCorresponde(compra, ctx);
    }

    /**
     * El paso que puede reintentarse: con la compra ENTREGA_CONFIRMADA (o PAGO_FALLIDO), marca y paga con claves
     * derivadas de la compra, asi que repetirlo no paga dos veces (nucleo deduplica por clave y por retencion).
     */
    Compra pagarSiCorresponde(Compra compra, ContextoSesion ctx) {
        switch (compra.estado()) {
            case "PAGADA" -> {
                return compra;
            }
            case "LIBERADA" -> throw CU139ComprarAAliado.vencida();
            case "ENTREGA_CONFIRMADA", "PAGO_FALLIDO" -> {
                // sigue abajo
            }
            default -> throw new ErrorDeNegocio(CodigoError.de(139, 6), "Esta compra ya esta " + compra.estado() + ".");
        }
        UUID retencion = compra.retencionId().orElseThrow();
        Respuesta marca =
                billetera.marcarEjecucionPendiente(retencion, CU139ComprarAAliado.derivada("marcar", compra.id()));
        if (marca.resultado() == Resultado.NO_DISPONIBLE) {
            throw CU139ComprarAAliado.noDisponible();
        }
        // Con la marca puesta, o con la retencion ya cerrada: si la cerro un pago anterior, pagar devuelve la misma
        // transaccion; si la libero el vencimiento, responde YA_CERRADA. Pagar es lo que distingue los dos casos.
        Respuesta pago = billetera.pagar(retencion, CU139ComprarAAliado.derivada("pagar", compra.id()));
        return switch (pago.resultado()) {
            case HECHO ->
                cu.enTransaccion(ctx, dsl -> {
                    compras.pagada(dsl, compra.id(), pago.referenciaId().orElseThrow(), cu.ahora());
                    return compras.ver(dsl, compra.id()).orElseThrow();
                });
            case YA_CERRADA -> {
                cu.enTransaccion(
                        ctx,
                        dsl -> compras.cerrar(
                                dsl,
                                compra.id(),
                                List.of("ENTREGA_CONFIRMADA", "PAGO_FALLIDO"),
                                "LIBERADA",
                                Optional.of("VENCIDA"),
                                true,
                                cu.ahora()));
                throw CU139ComprarAAliado.vencida();
            }
            case NO_DISPONIBLE -> throw CU139ComprarAAliado.noDisponible();
            default -> {
                // Rechazo definitivo (p. ej. sin cuenta de obligacion): la retencion SIGUE retenida porque el producto
                // ya se entrego; se resuelve por expediente, nunca automatico (diseño §3, paso 5).
                cu.enTransaccion(
                        ctx,
                        dsl -> compras.cerrar(
                                dsl,
                                compra.id(),
                                List.of("ENTREGA_CONFIRMADA"),
                                "PAGO_FALLIDO",
                                Optional.of(pago.resultado().name()),
                                false,
                                cu.ahora()));
                BITACORA.warn("compra {} PAGO_FALLIDO: {} — requiere Operaciones", compra.id(), pago.resultado());
                throw new ErrorDeNegocio(CodigoError.de(139, 10), "No se pudo completar el pago al aliado.");
            }
        };
    }

    Compra cancelar(UUID compraId, String clave, ContextoSesion ctx) {
        Compra compra = cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.ver(dsl, compraId)
                    .filter(x -> x.compradaPor().equals(ctx.usuarioId()))
                    .orElseThrow(CU139ComprarAAliado::noEncontrada);
            exigirOperacion(dsl, c, CANCELACION, clave);
            return c;
        });
        if ("LIBERADA".equals(compra.estado())) {
            return compra;
        }
        if (!"RETENIDA".equals(compra.estado())) {
            throw new ErrorDeNegocio(CodigoError.de(139, 6), "Esta compra ya esta " + compra.estado() + ".");
        }
        Respuesta r = billetera.liberar(
                compra.retencionId().orElseThrow(), CU139ComprarAAliado.derivada("liberar", compra.id()));
        if (r.resultado() == Resultado.NO_DISPONIBLE) {
            throw CU139ComprarAAliado.noDisponible();
        }
        if (r.resultado() != Resultado.HECHO && r.resultado() != Resultado.YA_CERRADA) {
            throw new ErrorDeNegocio(CodigoError.de(139, 10), "Tu billetera no permitio cancelar la compra.");
        }
        return cu.enTransaccion(ctx, dsl -> {
            compras.cerrar(
                    dsl, compra.id(), List.of("RETENIDA"), "LIBERADA", Optional.of("CANCELADA"), true, cu.ahora());
            Compra despues = compras.ver(dsl, compra.id()).orElseThrow();
            if (!"LIBERADA".equals(despues.estado())) {
                throw new ErrorDeNegocio(CodigoError.de(139, 6), "Esta compra ya esta " + despues.estado() + ".");
            }
            return despues;
        });
    }

    /**
     * {@code nucleo_financiero.retencion_liberada} de una compra (vencio o se cancelo): la compra RETENIDA queda LIBERADA
     * y devuelve su stock UNA vez. Si la compra ya estaba cerrada (por la cancelacion o porque el aliado confirmo y la
     * marca llego antes), el UPDATE no toca nada. La deduplicacion por evento la hace el consumidor.
     */
    boolean alLiberarseLaRetencion(DSLContext dsl, UUID compraId, UUID retencionId) {
        return compras.ver(dsl, compraId)
                .filter(c -> c.retencionId().map(retencionId::equals).orElse(false))
                .map(c -> compras.cerrar(
                        dsl,
                        c.id(),
                        List.of("RETENIDA", "ENTREGA_CONFIRMADA"),
                        "LIBERADA",
                        Optional.of("VENCIDA"),
                        true,
                        cu.ahora()))
                .orElse(false);
    }

    private Compra visibleParaElAliado(DSLContext dsl, UUID compraId, ContextoSesion ctx) {
        // BOLA: si no la representa, 404 igual que si no existiera (no se cuenta que existe).
        return compras.ver(dsl, compraId)
                .filter(c -> compras.representa(dsl, ctx.usuarioId(), c.socioId()))
                .orElseThrow(CU139ComprarAAliado::noEncontrada);
    }

    private void exigirOperacion(DSLContext dsl, Compra c, String tipo, String clave) {
        if (compras.registrarOperacion(dsl, c.id(), tipo, clave, cu.ahora())) {
            return;
        }
        var previa = compras.operacion(dsl, clave).orElseThrow();
        if (!previa.compraId().equals(c.id()) || !previa.tipo().equals(tipo)) {
            throw CU139ComprarAAliado.otraOperacion();
        }
    }
}
