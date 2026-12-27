package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.DevolucionSinSaldoRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Descuenta del fondo un recargo por mora que ya se devolvio, una sola vez por devolucion.
 *
 * <p>Si el fondo ya gasto esa plata no se descuenta una parte ni se falla (fallar reintentaba hasta la cola muerta): queda un
 * pendiente (R-GAR-20). Quien cubre la diferencia es una decision de negocio abierta; mientras tanto la toma una persona, y por
 * eso un pendiente no se aplica solo aunque vuelva a haber saldo.
 */
final class DescuentoDelRecargo {

    /** Por que camino volvio la plata. El nombre es la {@code referencia_tipo} del movimiento. */
    enum Camino {
        REVERSO_TRANSACCION("Reverso de un recargo por mora"),
        REEMBOLSO("Reembolso de un recargo por mora");

        private final String descripcion;

        Camino(String descripcion) {
            this.descripcion = descripcion;
        }
    }

    enum Resultado {
        HECHO,
        REPETIDO,
        SIN_SALDO
    }

    /** @param transaccionId la que saco la plata: un reverso es uno por original; reembolsos puede haber varios */
    record Devuelto(Camino camino, UUID transaccionId, BigDecimal importe, UUID correlacion) {

        /** B-02 · R-GAR-14: la clave es la del hecho, no la del evento. */
        String clave() {
            return "AJUSTE_CONTABLE|" + camino.name() + "|" + transaccionId;
        }
    }

    private final FondoRepositorio fondos;
    private final DevolucionSinSaldoRepositorio pendientes = new DevolucionSinSaldoRepositorio();

    DescuentoDelRecargo(FondoRepositorio fondos) {
        this.fondos = fondos;
    }

    Resultado aplicar(DSLContext dsl, UUID fondoId, Devuelto d, OffsetDateTime ahora) {
        // Con el fondo bloqueado: el saldo que se compara es el que se descuenta.
        var fondo = fondos.bloquear(dsl, fondoId).orElseThrow();
        if (pendientes.yaTratada(dsl, fondoId, d.clave(), d.camino().name(), d.transaccionId())) {
            return Resultado.REPETIDO;
        }
        Dinero monto = Dinero.de(d.importe(), fondo.moneda());
        if (monto.esMayorQue(fondo.saldoDisponible())) {
            pendientes.registrar(
                    dsl,
                    fondoId,
                    d.camino().name(),
                    d.transaccionId(),
                    monto,
                    fondo.saldoDisponible(),
                    d.correlacion(),
                    ahora);
            return Resultado.SIN_SALDO;
        }
        var movimiento = fondos.registrarMovimiento(
                dsl,
                fondoId,
                "AJUSTE_CONTABLE",
                monto,
                fondo.saldoDisponible().menos(monto),
                d.camino().name(),
                d.transaccionId(),
                d.camino().descripcion,
                null,
                d.clave(),
                ahora);
        if (movimiento.isEmpty()) {
            return Resultado.REPETIDO;
        }
        Dinero cero = Dinero.cero(fondo.moneda());
        if (!fondos.moverSaldo(dsl, fondoId, cero.menos(monto), cero, fondo.version())) {
            throw new IllegalStateException("El fondo " + fondoId + " cambio de version bajo candado.");
        }
        return Resultado.HECHO;
    }
}
