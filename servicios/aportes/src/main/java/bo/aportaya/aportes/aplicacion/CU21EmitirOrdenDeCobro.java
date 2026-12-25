package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.ComisionDePasanaku.CotizacionEnProceso;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H3.S1.M1 · Emite la orden de cobro de una obligación, con vencimiento y clave de idempotencia.
 *
 * <p>La vigencia ({@code vigencia}) es un parámetro del llamador: este caso de uso no inventa un plazo (regla
 * 97.5.4). Repetir la misma {@code (obligacion, clave)} devuelve la orden ya emitida, sin duplicar; la misma clave con
 * otro monto es un error, no una segunda orden (misma regla que {@code PasarelaDePagos}).
 *
 * <p><b>La comision de Pasanaku (H3.S8.M3, D21).</b> {@link Entrada#monto()} es la CUOTA: lo que llega al pozo. La orden
 * suma a esa cuota UNA linea de comision cotizada por `tarifas` ({@link ComisionDePasanaku}): el total del QR es
 * {@code cuota + comision}, la comision nunca se resta de la cuota y la base la fija un porcentaje unico, sin descuentos
 * ni exenciones (esta clase no acepta ningun descuento). El porcentaje NO se decide aca (regla 97.5.4). Sin cotizacion
 * (tarifas caido, sin concepto, cuerpo que no cuadra) la orden NO se emite (AP-CU21-12): ni se inventa una comision ni se
 * cobra sin saberla. La orden vence a mas tardar cuando vence la cotizacion, de modo que el pago siempre llega con el
 * precio que la persona vio.
 */
@Service
public class CU21EmitirOrdenDeCobro {

    private static final Duration TRAMO_DE_COTIZACION = Duration.ofMinutes(10);
    /** Cuanto se espera a otro toque que esta cotizando: en total, menos de tres segundos. */
    private static final int INTENTOS = 5;

    private static final Duration PRIMERA_ESPERA = Duration.ofMillis(100);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final OrdenCobroRepositorio ordenes;
    private final Reloj reloj;
    private final ObligacionRepositorio obligaciones;
    private final ComisionDePasanaku comision;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public CU21EmitirOrdenDeCobro(
            Datos datos,
            PlatformTransactionManager transacciones,
            OrdenCobroRepositorio ordenes,
            Reloj reloj,
            ObligacionRepositorio obligaciones,
            ComisionDePasanaku comision) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.ordenes = ordenes;
        this.reloj = reloj;
        this.obligaciones = obligaciones;
        this.comision = comision;
    }

    public record Entrada(
            UUID obligacionId,
            UUID proveedorId,
            Dinero monto,
            String referenciaUnica,
            String claveIdempotencia,
            Duration vigencia,
            UUID usuarioPagadorId) {

        public Entrada {
            if (claveIdempotencia == null || claveIdempotencia.isBlank()) {
                throw new IllegalArgumentException("La orden de cobro exige clave de idempotencia.");
            }
            if (monto == null || monto.esCero() || monto.esNegativo()) {
                throw new IllegalArgumentException("El monto de una orden de cobro debe ser positivo.");
            }
            if (vigencia == null || vigencia.isZero() || vigencia.isNegative()) {
                throw new IllegalArgumentException("La orden de cobro exige una vigencia positiva.");
            }
            if (usuarioPagadorId == null) {
                throw new IllegalArgumentException("La orden de cobro exige quien paga.");
            }
            if (referenciaUnica == null || referenciaUnica.isBlank()) {
                throw new IllegalArgumentException("La orden de cobro exige referencia única.");
            }
        }
    }

    /**
     * Tres pasos: mirar, cotizar, guardar. A `tarifas` se le pregunta FUERA de toda transaccion (invariante 6): si tarda, no
     * hay candado ni conexion esperandola. Si dos toques cotizan a la vez, `tarifas` atiende a uno y al otro le dice que
     * espere: el que espera vuelve a mirar, y encuentra la orden del primero.
     */
    public Orden emitir(Entrada e, ContextoSesion ctx) {
        for (int intento = 1; ; intento++) {
            var emitida = reloj.ahora().atOffset(ZoneOffset.UTC);
            Antes antes = Objects.requireNonNull(
                    transaccion.execute(t -> datos.conContexto(ctx, dsl -> mirar(dsl, e, emitida))));
            if (antes.previa().isPresent()) {
                return verificarMismaCuota(antes.previa().get(), e);
            }
            try {
                var cotizacion = cotizacionUtil(comision.cotizar(antes.pedido()), e, emitida);
                return transaccion.execute(t -> datos.conContexto(ctx, dsl -> guardar(dsl, e, cotizacion, emitida)));
            } catch (CotizacionEnProceso otroToque) {
                if (intento == INTENTOS || !esperar(intento)) {
                    throw sinComision();
                }
            }
        }
    }

    /** Un reintento con la misma clave devuelve la orden ya emitida, sin cotizar: el precio es el que la persona ya vio. */
    private Antes mirar(DSLContext dsl, Entrada e, OffsetDateTime emitida) {
        var previa = ordenes.porClave(dsl, e.obligacionId(), e.claveIdempotencia());
        if (previa.isPresent()) {
            return new Antes(previa, null);
        }
        var obligacion = obligaciones
                .ver(dsl, e.obligacionId())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(21, 1), "Esa obligacion no existe."));
        exigirSinPagoEnProceso(dsl, e);
        return new Antes(
                previa,
                new ComisionDePasanaku.Pedido(
                        obligacion.periodoId(), obligacion.grupoId(), e.monto(), claveDeLaCotizacion(e, emitida)));
    }

    /** Lo que se miro antes de cotizar se vuelve a mirar, ahora con el candado: mientras tanto pudo cambiar. */
    private Orden guardar(DSLContext dsl, Entrada e, ComisionDePasanaku.Cotizacion cotizacion, OffsetDateTime emitida) {
        ordenes.bloquearClave(dsl, e.obligacionId(), e.claveIdempotencia());
        var previa = ordenes.porClave(dsl, e.obligacionId(), e.claveIdempotencia());
        if (previa.isPresent()) {
            return verificarMismaCuota(previa.get(), e);
        }
        exigirSinPagoEnProceso(dsl, e);
        Dinero total = e.monto().mas(cotizacion.total());
        ordenes.insertarSiNueva(
                dsl,
                UUID.randomUUID(),
                e.obligacionId(),
                e.proveedorId(),
                total.monto(),
                total.moneda().name(),
                e.referenciaUnica(),
                emitida,
                venceEn(e, cotizacion, emitida),
                e.claveIdempotencia(),
                e.usuarioPagadorId(),
                cotizacion.total().monto(),
                cotizacion.cotizacionId());
        return ordenes.porClave(dsl, e.obligacionId(), e.claveIdempotencia())
                .map(orden -> verificarMismaCuota(orden, e))
                .orElseThrow(() -> new IllegalStateException("La orden no quedó registrada."));
    }

    private void exigirSinPagoEnProceso(DSLContext dsl, Entrada e) {
        if (enProceso.hayEn(dsl, e.obligacionId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 18),
                    "Ya hay un pago de esta cuota en proceso. Espera a que se confirme antes de pagarla por QR.");
        }
    }

    private static ComisionDePasanaku.Cotizacion cotizacionUtil(
            Optional<ComisionDePasanaku.Cotizacion> cotizada, Entrada e, OffsetDateTime emitida) {
        var cotizacion = cotizada.orElseThrow(CU21EmitirOrdenDeCobro::sinComision);
        if (cotizacion.total().moneda() != e.monto().moneda()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 12), "La comision llego en otra moneda que la cuota: no se emite la orden.");
        }
        if (!venceEn(e, cotizacion, emitida).isAfter(emitida)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 12), "La cotizacion de la comision ya vencio: no se emite la orden.");
        }
        return cotizacion;
    }

    /** La orden no vive mas que la cotizacion: pagarla vencida seria cobrar un precio que la persona ya no vio. */
    private static OffsetDateTime venceEn(Entrada e, ComisionDePasanaku.Cotizacion cotizacion, OffsetDateTime emitida) {
        OffsetDateTime vence = emitida.plus(e.vigencia());
        return cotizacion.validaHasta().isBefore(vence) ? cotizacion.validaHasta() : vence;
    }

    /** Se duplica en cada intento, con un poco de azar para que dos toques no vuelvan juntos. */
    private static boolean esperar(int intento) {
        long base = PRIMERA_ESPERA.toMillis() << (intento - 1);
        try {
            Thread.sleep(base + ThreadLocalRandom.current().nextLong(base));
            return true;
        } catch (InterruptedException cortado) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static ErrorDeNegocio sinComision() {
        return new ErrorDeNegocio(
                CodigoError.de(21, 12), "No pudimos calcular la comision de Pasanaku: intentalo de nuevo.");
    }

    private record Antes(Optional<Orden> previa, ComisionDePasanaku.Pedido pedido) {}

    /**
     * Estable para los reintentos de la misma emision, pero no para siempre: si la cotizacion quedo guardada y la orden no
     * llego a emitirse, pasado este rato se pide otra. Con una clave fija, la vencida trababa esa orden sin salida. Es
     * menos que la vigencia de una cotizacion (15 minutos, `tarifas`), asi que nunca se recibe una vencida.
     */
    private static String claveDeLaCotizacion(Entrada e, OffsetDateTime ahora) {
        long tramo = ahora.toEpochSecond() / TRAMO_DE_COTIZACION.toSeconds();
        return "orden-comision:" + e.obligacionId() + ":" + e.claveIdempotencia() + ":" + tramo;
    }

    private static Orden verificarMismaCuota(Orden orden, Entrada e) {
        if (orden.cuota().compareTo(e.monto().monto()) != 0
                || !orden.moneda().equals(e.monto().moneda().name())) {
            throw new IllegalStateException("La clave de idempotencia ya identifica una orden con otro monto.");
        }
        return orden;
    }
}
