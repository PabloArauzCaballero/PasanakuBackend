package bo.aportaya.aportes.aplicacion;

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
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    private final Datos datos;
    private final OrdenCobroRepositorio ordenes;
    private final Reloj reloj;
    private final ObligacionRepositorio obligaciones;
    private final ComisionDePasanaku comision;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public CU21EmitirOrdenDeCobro(
            Datos datos,
            OrdenCobroRepositorio ordenes,
            Reloj reloj,
            ObligacionRepositorio obligaciones,
            ComisionDePasanaku comision) {
        this.datos = datos;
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

    @Transactional
    public Orden emitir(Entrada e, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var emitida = reloj.ahora().atOffset(ZoneOffset.UTC);

            // Un reintento con la misma clave devuelve la orden ya emitida: no vuelve a cotizar (el precio es el que la
            // persona ya vio) ni depende de que `tarifas` este de pie.
            // El candado evita que dos toques simultaneos coticen a la vez: tarifas rechaza al segundo (409, en
            // proceso).
            ordenes.bloquearClave(dsl, e.obligacionId(), e.claveIdempotencia());
            var previa = ordenes.porClave(dsl, e.obligacionId(), e.claveIdempotencia());
            if (previa.isPresent()) {
                return verificarMismaCuota(previa.get(), e);
            }

            var obligacion = obligaciones
                    .ver(dsl, e.obligacionId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(21, 1), "Esa obligacion no existe."));
            if (enProceso.hayEn(dsl, obligacion.id())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 18),
                        "Ya hay un pago de esta cuota en proceso. Espera a que se confirme antes de pagarla por QR.");
            }
            var cotizacion = comision.cotizar(new ComisionDePasanaku.Pedido(
                            obligacion.periodoId(), obligacion.grupoId(), e.monto(), claveDeLaCotizacion(e, emitida)))
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(21, 12),
                            "No pudimos calcular la comision de Pasanaku: intentalo de nuevo."));
            if (cotizacion.total().moneda() != e.monto().moneda()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 12), "La comision llego en otra moneda que la cuota: no se emite la orden.");
            }
            // La orden no vive mas que la cotizacion: pagar con una comision vencida seria cobrar un precio que la
            // persona
            // ya no vio. Una cotizacion que ya vencio al emitir no sirve.
            OffsetDateTime vence = emitida.plus(e.vigencia());
            if (cotizacion.validaHasta().isBefore(vence)) {
                vence = cotizacion.validaHasta();
            }
            if (!vence.isAfter(emitida)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 12), "La cotizacion de la comision ya vencio: no se emite la orden.");
            }
            Dinero total = e.monto().mas(cotizacion.total());

            boolean nueva = ordenes.insertarSiNueva(
                    dsl,
                    UUID.randomUUID(),
                    e.obligacionId(),
                    e.proveedorId(),
                    total.monto(),
                    total.moneda().name(),
                    e.referenciaUnica(),
                    emitida,
                    vence,
                    e.claveIdempotencia(),
                    e.usuarioPagadorId(),
                    cotizacion.total().monto(),
                    cotizacion.cotizacionId());
            Orden orden = ordenes.porClave(dsl, e.obligacionId(), e.claveIdempotencia())
                    .orElseThrow(() -> new IllegalStateException("La orden no quedó registrada."));
            // Una carrera: otra emision con la misma clave gano el insert entre el SELECT y el INSERT. Es la misma
            // orden.
            return nueva ? orden : verificarMismaCuota(orden, e);
        });
    }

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
