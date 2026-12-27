package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Apartado;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.Sucursal;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ComprasAMediasRepositorio;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.AutorizacionDeEntrega;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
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

    private final Datos datos;
    private final CompraAAliadoRepositorio compras;
    private final BilleteraDeCompras billetera;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final int diasDeRetencion;
    private final EntregaDeCompra entrega;
    private final CierreDeCompra cierre;
    private final PendientesDeCompra pendientes;
    private final AltaDeCompra alta;
    private final SucursalesRepositorio sucursales;

    public CU139ComprarAAliado(
            Datos datos,
            CompraAAliadoRepositorio compras,
            BilleteraDeCompras billetera,
            CU167EntregarConCodigo codigos,
            SucursalesRepositorio sucursales,
            AutorizacionDeEntrega autorizacion,
            EsperaDeReintentos espera,
            AvisosDeCompra avisos,
            ReclamoAlEntregar reclamo,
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
        this.sucursales = sucursales;
        this.alta = new AltaDeCompra(this, compras, sucursales, diasDeRetencion, espera.consultarTras());
        this.entrega = new EntregaDeCompra(this, compras, billetera, codigos, autorizacion, avisos, reclamo);
        var aMedias = new ComprasAMediasRepositorio();
        this.cierre = new CierreDeCompra(this, compras, aMedias, billetera, avisos, espera.primera());
        this.pendientes = new PendientesDeCompra(this, aMedias, entrega, cierre, espera, avisos, diasDeRetencion);
    }

    // ------------------------------------------------------------------ comprar

    public Vista comprar(EntradaCompra e, String clave, ContextoSesion ctx) {
        return vista(comprarCompra(e, clave, ctx), ctx);
    }

    private Compra comprarCompra(EntradaCompra e, String clave, ContextoSesion ctx) {
        Compra compra = enTransaccion(ctx, dsl -> alta.registrarOReanudar(dsl, e, clave, ctx));
        if ("RECHAZADA".equals(compra.estado())) {
            throw RechazoDeCompra.por(compra.motivoCierre().orElse("")); // la misma respuesta que la primera vez
        }
        if (!"PENDIENTE_RETENCION".equals(compra.estado())) {
            return compra;
        }
        OffsetDateTime vence = compra.creadaEn().plusDays(diasDeRetencion);
        Respuesta r = billetera.retener(
                new Apartado(
                        compra.id(),
                        compra.cuentaBilleteraId(),
                        compra.monto(),
                        compra.moneda(),
                        vence,
                        compra.publicacionId(),
                        clave,
                        e.evidenciaMfa()),
                derivada("retener", compra.id()));
        return switch (r.resultado()) {
            case HECHO -> cierre.apartada(compra, r, vence, false, ctx);
            case NO_DISPONIBLE -> throw noDisponible(r);
            default -> {
                enTransaccion(
                        ctx,
                        dsl -> compras.cerrar(
                                dsl,
                                compra.id(),
                                List.of("PENDIENTE_RETENCION"),
                                "RECHAZADA",
                                Optional.of(r.resultado().name()),
                                true,
                                ahora()));
                BITACORA.info("compra {} rechazada por la billetera: {}", compra.id(), r.resultado());
                throw RechazoDeCompra.por(r.resultado().name());
            }
        };
    }

    // ------------------------------------------------------------------ confirmar la entrega

    /** El codigo de un solo uso (CU-167): solo quien compro; para otra persona la compra no existe. */
    public CU167EntregarConCodigo.CodigoEmitido emitirCodigo(UUID compraId, ContextoSesion ctx) {
        return entrega.emitirCodigo(compraId, ctx);
    }

    /** La ruta en desuso (4.0.0): sin decir el negocio. Quien puede es la misma regla que en el portal. */
    public Vista confirmarEntrega(UUID compraId, String codigo, String clave, ContextoSesion ctx) {
        return vista(entrega.confirmar(compraId, Optional.empty(), codigo, clave, ctx), ctx);
    }

    /** La confirmacion desde el portal de {@code socioId}: una compra de otro negocio es 404. */
    public void confirmarEntrega(UUID socioId, UUID compraId, String codigo, String clave, ContextoSesion ctx) {
        entrega.confirmar(compraId, Optional.of(socioId), codigo, clave, ctx);
    }

    /**
     * Lo que quedo a medias con nucleo caido (CU-167 5a, CU-139): entregas confirmadas sin pagar, cancelaciones sin
     * liberar y compras que nunca supieron si su saldo se aparto. Devuelve cuantas se terminaron.
     */
    public int retomar(int tope) {
        return pendientes.correr(tope);
    }

    /** Cuantas compras con plata apartada necesitan que las mire una persona. */
    public int trabadas() {
        return pendientes.trabadas();
    }

    public Vista cancelar(UUID compraId, String clave, ContextoSesion ctx) {
        return vista(cierre.cancelar(compraId, clave, ctx), ctx);
    }

    /**
     * {@code nucleo_financiero.retencion_liberada} de una compra (vencio o se cancelo): la compra queda LIBERADA y
     * devuelve su stock UNA vez (ver {@link CierreDeCompra}). La deduplicacion por evento la hace el consumidor.
     */
    public boolean alLiberarseLaRetencion(DSLContext dsl, UUID compraId, UUID retencionId, ContextoSesion ctx) {
        return cierre.alLiberarseLaRetencion(dsl, compraId, retencionId, ctx);
    }

    // ------------------------------------------------------------------ compartido

    /**
     * Con el rol de sistema: la politica de fila de {@code compra_a_aliado} deja LEER a quien compro y reserva toda
     * escritura al sistema. Quien puede que lo decide cada operacion antes de escribir (dueno, representante).
     */
    <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return transaccion.execute(
                t -> datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> trabajo.apply(dsl))));
    }

    /** La clave hacia nucleo nace de la compra: cada reintento manda la MISMA (regla 91.1.4). */
    static String derivada(String paso, UUID compraId) {
        return UUID.nameUUIDFromBytes((paso + ":" + compraId).getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    /** Con la precision de la base: el vencimiento sale de aca, y el reintento lo lee de ahi y tiene que pedir lo mismo. */
    OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
    }

    static ErrorDeNegocio otraOperacion() {
        return new ErrorDeNegocio(CodigoError.de(139, 8), "Esa clave ya identifica otra operacion.");
    }

    static ErrorDeNegocio vencida() {
        return new ErrorDeNegocio(
                CodigoError.de(139, 7),
                "La compra vencio antes de confirmarse la entrega: el saldo ya volvio a la persona.");
    }

    static ErrorDeNegocio noDisponible(Respuesta r) {
        return new BilleteraNoDisponible(r.codigo());
    }

    static CompraNoEncontrada noEncontrada() {
        return new CompraNoEncontrada();
    }

    /** 404 sin contar por que (BOLA). */
    public static final class CompraNoEncontrada extends RuntimeException {
        public CompraNoEncontrada() {
            super("compra no encontrada");
        }
    }

    /** 503: nucleo no respondio; reintentar con la misma clave retoma. */
    public static final class BilleteraNoDisponible extends ErrorDeNegocio {
        private final String origen;

        public BilleteraNoDisponible() {
            this("SIN_RESPUESTA");
        }

        /** @param origen con que codigo dijo nucleo que no; es para Operaciones, a la persona no le llega. */
        public BilleteraNoDisponible(String origen) {
            super(CodigoError.de(139, 9), "No pudimos hablar con tu billetera. Volve a intentar en un momento.");
            this.origen = origen;
        }

        String origen() {
            return origen;
        }
    }

    private Vista vista(Compra c, ContextoSesion ctx) {
        var sucursal = c.sucursalId().flatMap(id -> enTransaccion(ctx, dsl -> sucursales.una(dsl, c.socioId(), id)));
        return new Vista(c.id(), c.publicacionId(), c.estado(), c.monto(), c.moneda(), c.expiraEn(), sucursal);
    }

    /** Lo que la persona o el aliado ven de la compra: sin la billetera ni la retencion (respuesta minima). */
    public record Vista(
            UUID compraId,
            UUID publicacionId,
            String estado,
            BigDecimal monto,
            String moneda,
            Optional<OffsetDateTime> venceEn,
            Optional<Sucursal> sucursal) {}

    public record EntradaCompra(
            UUID publicacionId,
            UUID cuentaBilleteraId,
            BigDecimal montoEsperado,
            String moneda,
            Optional<UUID> sucursalId,
            Optional<String> evidenciaMfa) {

        /** Nunca la evidencia (regla 90.2.9). */
        @Override
        public String toString() {
            return "EntradaCompra[publicacionId=" + publicacionId + "]";
        }
    }
}
