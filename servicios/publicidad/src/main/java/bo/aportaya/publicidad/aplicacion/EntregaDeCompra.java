package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.AvisosDeCompra.Hecho;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ComprasAMediasRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.AutorizacionDeEntrega;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CU-139 · lo que pasa con una compra despues de retenerse (CORR-C H5): el aliado confirma la entrega y se le paga. Lo
 * que la cierra sin entrega esta en {@link CierreDeCompra}. Parte de {@link CU139ComprarAAliado}, separada por tamano.
 *
 * <p><b>Carrera confirmar vs vencer</b> (REV-C R-C-04a): primero la compra pasa a ENTREGA_CONFIRMADA, despues nucleo
 * marca la retencion para que no venza, y recien despues paga. Si el vencimiento gano, nucleo responde YA_CERRADA: la
 * compra queda LIBERADA con el stock devuelto una vez y el aliado ve AP-CU139-07.
 */
final class EntregaDeCompra {

    private static final Logger BITACORA = LoggerFactory.getLogger(EntregaDeCompra.class);
    static final String ENTREGA = "ENTREGA";
    /** Nucleo dijo que no por una regla: no se reintenta solo, lo mira una persona. */
    private static final String PAGO_RECHAZADO = "PAGO_RECHAZADO";

    private final CU139ComprarAAliado cu;
    private final CompraAAliadoRepositorio compras;
    private final BilleteraDeCompras billetera;
    private final AvisosDeCompra avisos;
    private final CU167EntregarConCodigo codigos;
    private final AutorizacionDeEntrega autorizacion;
    private final OperacionesDeCompra operaciones;
    private final ReclamoAlEntregar reclamo;

    EntregaDeCompra(
            CU139ComprarAAliado cu,
            CompraAAliadoRepositorio compras,
            BilleteraDeCompras billetera,
            CU167EntregarConCodigo codigos,
            AutorizacionDeEntrega autorizacion,
            AvisosDeCompra avisos,
            ReclamoAlEntregar reclamo) {
        this.reclamo = reclamo;
        this.avisos = avisos;
        this.cu = cu;
        this.codigos = codigos;
        this.compras = compras;
        this.billetera = billetera;
        this.autorizacion = autorizacion;
        this.operaciones = new OperacionesDeCompra(compras);
    }

    CU167EntregarConCodigo.CodigoEmitido emitirCodigo(UUID compraId, ContextoSesion ctx) {
        return cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.bloqueada(dsl, compraId)
                    .filter(x -> x.compradaPor().equals(ctx.usuarioId()))
                    .orElseThrow(CU139ComprarAAliado::noEncontrada);
            if (c.cancelacionPedidaEn().isPresent() && "RETENIDA".equals(c.estado())) {
                throw CierreDeCompra.cancelandose();
            }
            return codigos.emitir(dsl, c, cu.ahora());
        });
    }

    /**
     * Con la compra bloqueada: autoriza, usa el codigo (CU-167) y pasa a ENTREGA_CONFIRMADA en la misma transaccion. Un
     * codigo rechazado tambien confirma la transaccion, para que el intento quede contado; el error sale despues. Si la
     * entrega YA estaba confirmada, el codigo no se vuelve a pedir: solo falta terminar el pago.
     */
    Compra confirmar(UUID compraId, Optional<UUID> socioId, String codigo, String clave, ContextoSesion ctx) {
        AtomicReference<ErrorDeNegocio> rechazo = new AtomicReference<>();
        Compra compra = cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.bloqueada(dsl, compraId).orElseThrow(CU139ComprarAAliado::noEncontrada);
            if (socioId.filter(s -> !s.equals(c.socioId())).isPresent()) {
                throw CU139ComprarAAliado.noEncontrada();
            }
            autorizacion.exigir(dsl, c, ctx);
            operaciones.exigirLibre(dsl, c, ENTREGA, clave);
            if (c.cancelacionPedidaEn().isPresent() && "RETENIDA".equals(c.estado())) {
                throw CierreDeCompra.cancelandose();
            }
            if ("RETENIDA".equals(c.estado())) {
                var motivo = codigos.usar(dsl, c.id(), codigo, cu.ahora());
                if (motivo.isPresent()) {
                    rechazo.set(motivo.get());
                    return c;
                }
                if (!compras.confirmarEntrega(dsl, c.id(), ctx.usuarioId(), cu.ahora())) {
                    throw new IllegalStateException("la compra cambio estando bloqueada");
                }
                avisos.decir(dsl, c, Hecho.ENTREGADA, ctx);
                reclamo.alEntregar(dsl, c, cu.ahora(), ctx);
            }
            operaciones.registrar(dsl, c, ENTREGA, clave, cu.ahora());
            return compras.ver(dsl, c.id()).orElseThrow();
        });
        if (rechazo.get() != null) {
            throw rechazo.get();
        }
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
            throw CU139ComprarAAliado.noDisponible(marca);
        }
        if (marca.resultado() != Resultado.HECHO && marca.resultado() != Resultado.YA_CERRADA) {
            throw pagoRechazado(compra, marca, ctx);
        }
        // Con la marca puesta, o con la retencion ya cerrada: si la cerro un pago anterior, pagar devuelve la misma
        Respuesta pago = billetera.pagar(retencion, CU139ComprarAAliado.derivada("pagar", compra.id()));
        return switch (pago.resultado()) {
            case HECHO ->
                cu.enTransaccion(ctx, dsl -> {
                    if (compras.pagada(dsl, compra.id(), pago.referenciaId().orElseThrow(), cu.ahora())
                            && !new ComprasAMediasRepositorio().estaRevertida(dsl, compra.id())) {
                        avisos.decir(dsl, compra, Hecho.PAGO_ACREDITADO, ctx);
                    }
                    return compras.ver(dsl, compra.id()).orElseThrow();
                });
            case YA_CERRADA -> {
                cu.enTransaccion(ctx, dsl -> {
                    boolean cerro = compras.cerrar(
                            dsl,
                            compra.id(),
                            List.of("ENTREGA_CONFIRMADA", "PAGO_FALLIDO"),
                            "LIBERADA",
                            Optional.of("VENCIDA"),
                            true,
                            cu.ahora());
                    if (cerro) {
                        avisos.decir(dsl, compra, Hecho.VENCIDA, ctx);
                    }
                    return cerro;
                });
                throw CU139ComprarAAliado.vencida();
            }
            case NO_DISPONIBLE -> throw CU139ComprarAAliado.noDisponible(pago);
            default -> throw pagoRechazado(compra, pago, ctx);
        };
    }

    /**
     * Rechazo definitivo de nucleo (p. ej. sin cuenta de obligacion): la retencion SIGUE retenida porque el producto ya se
     * entrego; se resuelve por expediente, nunca automatico (diseño §3, paso 5).
     */
    private ErrorDeNegocio pagoRechazado(Compra compra, Respuesta r, ContextoSesion ctx) {
        cu.enTransaccion(ctx, dsl -> {
            compras.cerrar(
                    dsl,
                    compra.id(),
                    List.of("ENTREGA_CONFIRMADA", "PAGO_FALLIDO"),
                    "PAGO_FALLIDO",
                    Optional.of(PAGO_RECHAZADO),
                    false,
                    cu.ahora());
            if (!"PAGO_FALLIDO".equals(compra.estado())) {
                avisos.decir(dsl, compra, Hecho.PAGO_RECHAZADO, ctx);
            }
            return new ComprasAMediasRepositorio().anotarError(dsl, compra.id(), r.codigo());
        });
        BITACORA.error("compra {} PAGO_FALLIDO: {} — requiere Operaciones", compra.id(), r.resultado());
        return new ErrorDeNegocio(CodigoError.de(139, 10), "No se pudo completar el pago al aliado.");
    }
}
