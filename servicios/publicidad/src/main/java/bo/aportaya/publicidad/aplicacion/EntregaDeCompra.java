package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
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
    private final CU167EntregarConCodigo codigos;

    EntregaDeCompra(
            CU139ComprarAAliado cu,
            CompraAAliadoRepositorio compras,
            BilleteraDeCompras billetera,
            CU167EntregarConCodigo codigos) {
        this.cu = cu;
        this.codigos = codigos;
        this.compras = compras;
        this.billetera = billetera;
    }

    CU167EntregarConCodigo.CodigoEmitido emitirCodigo(UUID compraId, ContextoSesion ctx) {
        return cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.bloqueada(dsl, compraId)
                    .filter(x -> x.compradaPor().equals(ctx.usuarioId()))
                    .orElseThrow(CU139ComprarAAliado::noEncontrada);
            return codigos.emitir(dsl, c, cu.ahora());
        });
    }

    /** Ver {@link CU139ComprarAAliado#retomarPagos}. */
    int retomarPagos(Duration antiguedad, int tope) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        int pagadas = 0;
        for (Compra c : cu.enTransaccion(
                sistema, dsl -> compras.entregadasSinPagar(dsl, cu.ahora().minus(antiguedad), tope))) {
            try {
                pagarSiCorresponde(c, sistema);
                pagadas++;
            } catch (CU139ComprarAAliado.BilleteraNoDisponible caida) {
                BITACORA.warn("pagos de entregas: la billetera no responde; se reintenta en la proxima corrida");
                break;
            } catch (ErrorDeNegocio definitivo) {
                BITACORA.warn(
                        "compra {}: el pago no se pudo retomar ({})",
                        c.id(),
                        definitivo.codigo().valor());
            }
        }
        return pagadas;
    }

    /** Quien puede confirmar ESTA compra; lanza si no. */
    interface Autorizacion {
        void exigir(DSLContext dsl, Compra compra);
    }

    /**
     * Con la compra bloqueada: autoriza, usa el codigo (CU-167) y pasa a ENTREGA_CONFIRMADA en la misma transaccion. Un
     * codigo rechazado tambien confirma la transaccion, para que el intento quede contado; el error sale despues. Si la
     * entrega YA estaba confirmada, el codigo no se vuelve a pedir: solo falta terminar el pago.
     */
    Compra confirmar(UUID compraId, String codigo, String clave, ContextoSesion ctx, Autorizacion autorizacion) {
        AtomicReference<ErrorDeNegocio> rechazo = new AtomicReference<>();
        Compra compra = cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.bloqueada(dsl, compraId).orElseThrow(CU139ComprarAAliado::noEncontrada);
            autorizacion.exigir(dsl, c);
            exigirClaveLibre(dsl, c, ENTREGA, clave);
            if ("RETENIDA".equals(c.estado())) {
                var motivo = codigos.usar(dsl, c.id(), codigo, cu.ahora());
                if (motivo.isPresent()) {
                    rechazo.set(motivo.get());
                    return c;
                }
                if (!compras.confirmarEntrega(dsl, c.id(), ctx.usuarioId(), cu.ahora())) {
                    throw new IllegalStateException("la compra cambio estando bloqueada");
                }
            }
            exigirOperacion(dsl, c, ENTREGA, clave);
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

    /** La clave no puede ser de otra operacion. No la registra: un codigo mal escrito se corrige con la misma clave. */
    private void exigirClaveLibre(DSLContext dsl, Compra c, String tipo, String clave) {
        compras.operacion(dsl, clave)
                .filter(previa ->
                        !previa.compraId().equals(c.id()) || !previa.tipo().equals(tipo))
                .ifPresent(ajena -> {
                    throw CU139ComprarAAliado.otraOperacion();
                });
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
