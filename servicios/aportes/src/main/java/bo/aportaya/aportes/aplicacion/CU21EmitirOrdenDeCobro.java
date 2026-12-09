package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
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
 */
@Service
public class CU21EmitirOrdenDeCobro {

    private final Datos datos;
    private final OrdenCobroRepositorio ordenes;
    private final Reloj reloj;

    public CU21EmitirOrdenDeCobro(Datos datos, OrdenCobroRepositorio ordenes, Reloj reloj) {
        this.datos = datos;
        this.ordenes = ordenes;
        this.reloj = reloj;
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
            boolean nueva = ordenes.insertarSiNueva(
                    dsl,
                    UUID.randomUUID(),
                    e.obligacionId(),
                    e.proveedorId(),
                    e.monto().monto(),
                    e.monto().moneda().name(),
                    e.referenciaUnica(),
                    emitida,
                    emitida.plus(e.vigencia()),
                    e.claveIdempotencia(),
                    e.usuarioPagadorId());
            Orden orden = ordenes.porClave(dsl, e.obligacionId(), e.claveIdempotencia())
                    .orElseThrow(() -> new IllegalStateException("La orden no quedó registrada."));
            if (!nueva
                    && (orden.monto().compareTo(e.monto().monto()) != 0
                            || !orden.moneda().equals(e.monto().moneda().name()))) {
                throw new IllegalStateException("La clave de idempotencia ya identifica una orden con otro monto.");
            }
            return orden;
        });
    }
}
