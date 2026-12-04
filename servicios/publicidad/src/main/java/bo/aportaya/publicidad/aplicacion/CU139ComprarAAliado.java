package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-139 · Comprar a un aliado con saldo retenido (CORR-C H5). Saga en {@code publicidad}: app → publicidad (orquesta)
 * → nucleo-financiero (retiene, marca, ejecuta, libera). La plata nunca pasa por aca (RN-18: el organizador no
 * aparece; publicidad tampoco es caja).
 *
 * <p><b>Orden y compensacion</b> (regla 98.3): lo compensable primero. (1) en una transaccion local, la compra nace
 * {@code PENDIENTE_RETENCION} y reserva stock; (2) fuera de toda transaccion, nucleo retiene con una clave DERIVADA de
 * la compra (la misma en cada reintento); (3) en otra transaccion local, la compra pasa a {@code RETENIDA}, o a
 * {@code RECHAZADA} con el stock devuelto si nucleo rechazo. Si nucleo no responde, la compra queda pendiente y el
 * reintento con la misma {@code Idempotency-Key} retoma desde (2): nucleo devuelve la misma retencion.
 *
 * <p><b>Carrera confirmar vs vencer</b> (REV-C R-C-04a): la confirmacion marca la compra, pide a nucleo que la retencion
 * ya no venza ({@code ejecucion_pendiente}) y recien despues paga. Si el vencimiento gano, nucleo responde
 * {@code YA_CERRADA}: la compra queda LIBERADA y el aliado ve AP-CU139-07.
 *
 * <p>Los dias de retencion son un parametro de politica ({@code aportaya.publicidad.compras.dias-de-retencion}, 7 por
 * decision de Pablo del 2026-12-04), no una constante.
 */
@Service
public class CU139ComprarAAliado {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU139ComprarAAliado.class);
    static final String ENTREGA = "ENTREGA";
    static final String CANCELACION = "CANCELACION";

    private final Datos datos;
    private final CompraAAliadoRepositorio compras;
    private final BilleteraDeCompras billetera;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final int diasDeRetencion;

    public CU139ComprarAAliado(
            Datos datos,
            CompraAAliadoRepositorio compras,
            BilleteraDeCompras billetera,
            PlatformTransactionManager transacciones,
            Reloj reloj,
            @Value("${aportaya.publicidad.compras.dias-de-retencion}") int diasDeRetencion) {
        if (diasDeRetencion < 1) {
            throw new IllegalStateException("aportaya.publicidad.compras.dias-de-retencion tiene que ser >= 1");
        }
        this.datos = datos;
        this.compras = compras;
        this.billetera = billetera;
        this.transaccion = new TransactionTemplate(transacciones);
        this.reloj = reloj;
        this.diasDeRetencion = diasDeRetencion;
    }

    // ------------------------------------------------------------------ comprar

    public Vista comprar(EntradaCompra e, String clave, ContextoSesion ctx) {
        return vista(comprarCompra(e, clave, ctx));
    }

    private Compra comprarCompra(EntradaCompra e, String clave, ContextoSesion ctx) {
        Compra compra = enTransaccion(ctx, dsl -> registrarOReanudar(dsl, e, clave, ctx));
        if (!"PENDIENTE_RETENCION".equals(compra.estado())) {
            return compra;
        }
        OffsetDateTime vence = compra.creadaEn().plusDays(diasDeRetencion);
        Respuesta r = billetera.retener(
                compra.cuentaBilleteraId(),
                compra.monto(),
                compra.moneda(),
                compra.id(),
                vence,
                derivada("retener", compra.id()));
        switch (r.resultado()) {
            case HECHO -> {
                return enTransaccion(ctx, dsl -> {
                    compras.retenida(dsl, compra.id(), r.referenciaId().orElseThrow(), r.expiraEn().orElse(vence), ahora());
                    return compras.ver(dsl, compra.id()).orElseThrow();
                });
            }
            case NO_DISPONIBLE -> throw noDisponible();
            default -> {
                enTransaccion(ctx, dsl -> compras.cerrar(
                        dsl, compra.id(), List.of("PENDIENTE_RETENCION"), "RECHAZADA",
                        Optional.of(r.resultado().name()), true, ahora()));
                BITACORA.info("compra {} rechazada por la billetera: {}", compra.id(), r.resultado());
                if (r.resultado() == Resultado.SALDO_INSUFICIENTE) {
                    throw new ErrorDeNegocio(CodigoError.de(139, 4), "No te alcanza el saldo disponible para esta compra.");
                }
                throw new ErrorDeNegocio(CodigoError.de(139, 10), "Tu billetera no permitio esta compra.");
            }
        }
    }

    private Compra registrarOReanudar(DSLContext dsl, EntradaCompra e, String clave, ContextoSesion ctx) {
        Optional<Compra> previa = compras.porClave(dsl, clave);
        if (previa.isPresent()) {
            Compra p = previa.get();
            if (!p.compradaPor().equals(ctx.usuarioId())
                    || !p.publicacionId().equals(e.publicacionId())
                    || !p.cuentaBilleteraId().equals(e.cuentaBilleteraId())) {
                throw otraOperacion();
            }
            return p;
        }
        var ahora = ahora();
        var oferta = compras.ofertaALaVenta(dsl, e.publicacionId(), ahora)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(139, 2), "Esta oferta ya no esta a la venta."));
        if (oferta.entregaEstimadaDias() >= diasDeRetencion) {
            throw new ErrorDeNegocio(
                    CodigoError.de(139, 5),
                    "Esta oferta tarda mas en entregarse que el plazo en que tu saldo puede quedar apartado.");
        }
        if (!oferta.moneda().equals(e.moneda()) || oferta.precio().compareTo(e.montoEsperado()) != 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(139, 1),
                    "El precio cambio: revisalo antes de comprar.",
                    Map.of("precio", oferta.precio().toPlainString(), "moneda", oferta.moneda()));
        }
        if (!compras.reservarUna(dsl, oferta.id())) {
            throw new ErrorDeNegocio(CodigoError.de(139, 3), "No queda stock de esta oferta.");
        }
        var compra = new Compra(
                UUID.randomUUID(),
                oferta.id(),
                oferta.socioId(),
                ctx.usuarioId(),
                e.cuentaBilleteraId(),
                Optional.empty(),
                oferta.precio(),
                oferta.moneda(),
                "PENDIENTE_RETENCION",
                clave,
                Optional.empty(),
                Optional.empty(),
                ahora);
        compras.registrar(dsl, compra);
        return compra;
    }

    // ------------------------------------------------------------------ confirmar la entrega

    public Vista confirmarEntrega(UUID compraId, String clave, ContextoSesion ctx) {
        return vista(confirmarEntregaCompra(compraId, clave, ctx));
    }

    private Compra confirmarEntregaCompra(UUID compraId, String clave, ContextoSesion ctx) {
        Compra compra = enTransaccion(ctx, dsl -> {
            Compra c = visibleParaElAliado(dsl, compraId, ctx);
            exigirOperacion(dsl, c, ENTREGA, clave);
            if ("RETENIDA".equals(c.estado())) {
                compras.cerrar(dsl, c.id(), List.of("RETENIDA"), "ENTREGA_CONFIRMADA", Optional.empty(), false, ahora());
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
            case "LIBERADA" -> throw vencida();
            case "ENTREGA_CONFIRMADA", "PAGO_FALLIDO" -> {
                // sigue abajo
            }
            default -> throw new ErrorDeNegocio(CodigoError.de(139, 6), "Esta compra ya esta " + compra.estado() + ".");
        }
        UUID retencion = compra.retencionId().orElseThrow();
        Respuesta marca = billetera.marcarEjecucionPendiente(retencion, derivada("marcar", compra.id()));
        if (marca.resultado() == Resultado.NO_DISPONIBLE) {
            throw noDisponible();
        }
        // Con la marca puesta, o con la retencion ya cerrada: si la cerro un pago anterior, pagar devuelve la misma
        // transaccion; si la libero el vencimiento, responde YA_CERRADA. Pagar es lo que distingue los dos casos.
        Respuesta pago = billetera.pagar(retencion, derivada("pagar", compra.id()));
        return switch (pago.resultado()) {
            case HECHO -> enTransaccion(ctx, dsl -> {
                compras.pagada(dsl, compra.id(), pago.referenciaId().orElseThrow(), ahora());
                return compras.ver(dsl, compra.id()).orElseThrow();
            });
            case YA_CERRADA -> {
                enTransaccion(ctx, dsl -> compras.cerrar(
                        dsl, compra.id(), List.of("ENTREGA_CONFIRMADA", "PAGO_FALLIDO"), "LIBERADA",
                        Optional.of("VENCIDA"), true, ahora()));
                throw vencida();
            }
            case NO_DISPONIBLE -> throw noDisponible();
            default -> {
                // Rechazo definitivo (p. ej. sin cuenta de obligacion): la retencion SIGUE retenida porque el producto
                // ya se entrego; se resuelve por expediente, nunca automatico (diseño §3, paso 5).
                enTransaccion(ctx, dsl -> compras.cerrar(
                        dsl, compra.id(), List.of("ENTREGA_CONFIRMADA"), "PAGO_FALLIDO",
                        Optional.of(pago.resultado().name()), false, ahora()));
                BITACORA.warn("compra {} PAGO_FALLIDO: {} — requiere Operaciones", compra.id(), pago.resultado());
                throw new ErrorDeNegocio(CodigoError.de(139, 10), "No se pudo completar el pago al aliado.");
            }
        };
    }

    // ------------------------------------------------------------------ cancelar

    public Vista cancelar(UUID compraId, String clave, ContextoSesion ctx) {
        return vista(cancelarCompra(compraId, clave, ctx));
    }

    private Compra cancelarCompra(UUID compraId, String clave, ContextoSesion ctx) {
        Compra compra = enTransaccion(ctx, dsl -> {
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
        Respuesta r = billetera.liberar(compra.retencionId().orElseThrow(), derivada("liberar", compra.id()));
        if (r.resultado() == Resultado.NO_DISPONIBLE) {
            throw noDisponible();
        }
        if (r.resultado() != Resultado.HECHO && r.resultado() != Resultado.YA_CERRADA) {
            throw new ErrorDeNegocio(CodigoError.de(139, 10), "Tu billetera no permitio cancelar la compra.");
        }
        return enTransaccion(ctx, dsl -> {
            compras.cerrar(dsl, compra.id(), List.of("RETENIDA"), "LIBERADA", Optional.of("CANCELADA"), true, ahora());
            Compra despues = compras.ver(dsl, compra.id()).orElseThrow();
            if (!"LIBERADA".equals(despues.estado())) {
                throw new ErrorDeNegocio(CodigoError.de(139, 6), "Esta compra ya esta " + despues.estado() + ".");
            }
            return despues;
        });
    }

    // ------------------------------------------------------------------ evento de nucleo

    /**
     * {@code nucleo_financiero.retencion_liberada} de una compra (vencio o se cancelo): la compra RETENIDA queda LIBERADA
     * y devuelve su stock UNA vez. Si la compra ya estaba cerrada (por la cancelacion o porque el aliado confirmo y la
     * marca llego antes), el UPDATE no toca nada. La deduplicacion por evento la hace el consumidor.
     */
    public boolean alLiberarseLaRetencion(DSLContext dsl, UUID compraId, UUID retencionId) {
        return compras.ver(dsl, compraId)
                .filter(c -> c.retencionId().map(retencionId::equals).orElse(false))
                .map(c -> compras.cerrar(
                        dsl, c.id(), List.of("RETENIDA", "ENTREGA_CONFIRMADA"), "LIBERADA", Optional.of("VENCIDA"), true,
                        ahora()))
                .orElse(false);
    }

    // ------------------------------------------------------------------ compartido

    private Compra visibleParaElAliado(DSLContext dsl, UUID compraId, ContextoSesion ctx) {
        // BOLA: si no la representa, 404 igual que si no existiera (no se cuenta que existe).
        return compras.ver(dsl, compraId)
                .filter(c -> compras.representa(dsl, ctx.usuarioId(), c.socioId()))
                .orElseThrow(CU139ComprarAAliado::noEncontrada);
    }

    private void exigirOperacion(DSLContext dsl, Compra c, String tipo, String clave) {
        if (compras.registrarOperacion(dsl, c.id(), tipo, clave, ahora())) {
            return;
        }
        var previa = compras.operacion(dsl, clave).orElseThrow();
        if (!previa.compraId().equals(c.id()) || !previa.tipo().equals(tipo)) {
            throw otraOperacion();
        }
    }

    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return transaccion.execute(t -> datos.conContexto(ctx, trabajo));
    }

    /** La clave hacia nucleo nace de la compra: cada reintento manda la MISMA (regla 91.1.4). */
    static String derivada(String paso, UUID compraId) {
        return UUID.nameUUIDFromBytes((paso + ":" + compraId).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }

    private static ErrorDeNegocio otraOperacion() {
        return new ErrorDeNegocio(CodigoError.de(139, 8), "Esa clave ya identifica otra operacion.");
    }

    private static ErrorDeNegocio vencida() {
        return new ErrorDeNegocio(
                CodigoError.de(139, 7),
                "La compra vencio antes de confirmarse la entrega: el saldo ya volvio a la persona.");
    }

    private static ErrorDeNegocio noDisponible() {
        return new BilleteraNoDisponible();
    }

    static CompraNoEncontrada noEncontrada() {
        return new CompraNoEncontrada();
    }

    /** 404 sin contar por que (BOLA). */
    public static final class CompraNoEncontrada extends RuntimeException {
        CompraNoEncontrada() {
            super("compra no encontrada");
        }
    }

    /** 503: nucleo no respondio; reintentar con la misma clave retoma. */
    public static final class BilleteraNoDisponible extends ErrorDeNegocio {
        BilleteraNoDisponible() {
            super(CodigoError.de(139, 9), "No pudimos hablar con tu billetera. Volve a intentar en un momento.");
        }
    }

    private static Vista vista(Compra c) {
        return new Vista(c.id(), c.publicacionId(), c.estado(), c.monto(), c.moneda(), c.expiraEn());
    }

    /** Lo que la persona o el aliado ven de la compra: sin la billetera ni la retencion (respuesta minima). */
    public record Vista(
            UUID compraId,
            UUID publicacionId,
            String estado,
            BigDecimal monto,
            String moneda,
            Optional<OffsetDateTime> venceEn) {}

    public record EntradaCompra(UUID publicacionId, UUID cuentaBilleteraId, BigDecimal montoEsperado, String moneda) {}
}
