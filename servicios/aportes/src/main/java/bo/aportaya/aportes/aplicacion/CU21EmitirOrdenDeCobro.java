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
import java.math.BigDecimal;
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
 * <p><b>La orden es la cuota.</b> El dueño retiro la comision sobre la cuota cobrada por QR (2026-12-30): el total del
 * QR es la cuota, con comision cero y sin cotizacion. Las ordenes ya emitidas con comision se cobran y se asientan como la
 * persona las vio ({@link AcreditacionDeOrdenDeCobro}).
 */
@Service
public class CU21EmitirOrdenDeCobro {

    private final Datos datos;
    private final OrdenCobroRepositorio ordenes;
    private final Reloj reloj;
    private final ObligacionRepositorio obligaciones;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public CU21EmitirOrdenDeCobro(
            Datos datos, OrdenCobroRepositorio ordenes, Reloj reloj, ObligacionRepositorio obligaciones) {
        this.datos = datos;
        this.ordenes = ordenes;
        this.reloj = reloj;
        this.obligaciones = obligaciones;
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

            // La cuota primero: dos emisiones de la misma cuota van de a una, con cualquier clave.
            var obligacion = obligaciones
                    .bloquear(dsl, e.obligacionId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(21, 1), "Esa obligacion no existe."));
            // Un reintento con la misma clave devuelve la orden ya emitida.
            ordenes.bloquearClave(dsl, e.obligacionId(), e.claveIdempotencia());
            var previa = ordenes.porClave(dsl, e.obligacionId(), e.claveIdempotencia());
            if (previa.isPresent()) {
                return verificarMismaCuota(previa.get(), e);
            }

            if (enProceso.hayEn(dsl, obligacion.id())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 18),
                        "Ya hay un pago de esta cuota en proceso. Espera a que se confirme antes de pagarla por QR.");
            }
            OffsetDateTime vence = emitida.plus(e.vigencia());
            ordenes.cerrarVivas(dsl, obligacion.id(), emitida);

            boolean nueva = ordenes.insertarSiNueva(
                    dsl,
                    UUID.randomUUID(),
                    e.obligacionId(),
                    e.proveedorId(),
                    e.monto().monto(),
                    e.monto().moneda().name(),
                    e.referenciaUnica(),
                    emitida,
                    vence,
                    e.claveIdempotencia(),
                    e.usuarioPagadorId(),
                    BigDecimal.ZERO,
                    null);
            Orden orden = ordenes.porClave(dsl, e.obligacionId(), e.claveIdempotencia())
                    .orElseThrow(() -> new IllegalStateException("La orden no quedó registrada."));
            // Una carrera: otra emision con la misma clave gano el insert entre el SELECT y el INSERT. Es la misma
            // orden.
            return nueva ? orden : verificarMismaCuota(orden, e);
        });
    }

    private static Orden verificarMismaCuota(Orden orden, Entrada e) {
        if (orden.cuota().compareTo(e.monto().monto()) != 0
                || !orden.moneda().equals(e.monto().moneda().name())) {
            throw new IllegalStateException("La clave de idempotencia ya identifica una orden con otro monto.");
        }
        return orden;
    }
}
