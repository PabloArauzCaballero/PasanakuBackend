package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.ComisionDePasanaku;
import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Doble DECLARADO de `tarifas` (regla 65): cumple el contrato de {@link ComisionDePasanaku} sin ser el servicio real. El
 * porcentaje y el redondeo son SINTETICOS de prueba (el real lo publica `tarifas`, regla 97.5.4); la clave identica devuelve
 * la misma cotizacion, como el productor. Lo verificado contra este doble NO es la integracion real: esa es
 * {@code ComisionDePasanakuPorHttpTest} contra un servidor HTTP que habla el cuerpo del productor.
 */
final class ComisionDoble implements ComisionDePasanaku {

    final List<Pedido> pedidos = new ArrayList<>();
    private final java.util.Map<String, Cotizacion> porClave = new java.util.HashMap<>();
    private final BigDecimal porcentaje;
    private final BigDecimal impuesto;
    private final boolean disponible;
    private final Instant ahora;
    private final Duration vigencia;

    private ComisionDoble(
            BigDecimal porcentaje, BigDecimal impuesto, boolean disponible, Instant ahora, Duration vigencia) {
        this.porcentaje = porcentaje;
        this.impuesto = impuesto;
        this.disponible = disponible;
        this.ahora = ahora;
        this.vigencia = vigencia;
    }

    /** Tarifario GRATUITO: comision cero. */
    static ComisionDoble sinComision(Instant ahora) {
        return new ComisionDoble(BigDecimal.ZERO, BigDecimal.ZERO, true, ahora, Duration.ofHours(24));
    }

    /** Un porcentaje unico sobre la cuota (SINTETICO), mas un porcentaje de impuesto sobre la comision. */
    static ComisionDoble conPorcentaje(String porcentaje, String impuesto, Instant ahora) {
        return new ComisionDoble(
                new BigDecimal(porcentaje), new BigDecimal(impuesto), true, ahora, Duration.ofHours(24));
    }

    static ComisionDoble conPorcentaje(String porcentaje, Instant ahora) {
        return conPorcentaje(porcentaje, "0", ahora);
    }

    /** Tarifas no contesta (red caida, circuito abierto, sin concepto): nada que cotizar. */
    static ComisionDoble caida() {
        return new ComisionDoble(BigDecimal.ZERO, BigDecimal.ZERO, false, Instant.EPOCH, Duration.ZERO);
    }

    ComisionDoble conVigencia(Duration vigencia) {
        return new ComisionDoble(porcentaje, impuesto, disponible, ahora, vigencia);
    }

    @Override
    public synchronized Optional<Cotizacion> cotizar(Pedido pedido) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new AssertionError("A tarifas se le pregunta sin ninguna transaccion abierta (invariante 6)");
        }
        pedidos.add(pedido);
        if (!disponible) {
            return Optional.empty();
        }
        return Optional.of(porClave.computeIfAbsent(pedido.clave(), k -> {
            Dinero cuota = pedido.cuota();
            var comision = Dinero.de(
                    cuota.monto().multiply(porcentaje).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP),
                    cuota.moneda());
            var imp = Dinero.de(
                    comision.monto().multiply(impuesto).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP),
                    cuota.moneda());
            return new Cotizacion(
                    UUID.randomUUID(),
                    comision,
                    imp,
                    comision.mas(imp),
                    OffsetDateTime.ofInstant(ahora.plus(vigencia), ZoneOffset.UTC));
        }));
    }
}
