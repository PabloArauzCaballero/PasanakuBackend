package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.SalidaCobro;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Piezas de {@link CU21CobrarAporte}: la fila del pago, su aviso y el pedido de debito. En la transaccion de quien llama. */
final class RegistroDelPago {

    private static final Logger BITACORA = LoggerFactory.getLogger(RegistroDelPago.class);

    private final PagoRepositorio pagos;
    private final ObligacionRepositorio obligaciones;
    private final Outbox outbox;

    RegistroDelPago(PagoRepositorio pagos, ObligacionRepositorio obligaciones, Outbox outbox) {
        this.pagos = pagos;
        this.obligaciones = obligaciones;
        this.outbox = outbox;
    }

    /**
     * Pagar con saldo: la plata sale de la billetera, y eso lo hace {@code nucleo-financiero} despues. Hasta que conteste, el
     * pago queda {@code EN_PROCESO} y la cuota NO cambia: decir «pagada» aca era prometer un debito que podia no ocurrir. Lo
     * cierra {@link CU21ConfirmarAporte} o {@link CU21CompensarAporte}.
     */
    SalidaCobro pedirElDebito(
            DSLContext dsl, EntradaCobro entrada, Obligacion obligacion, OffsetDateTime ahora, ContextoSesion ctx) {
        UUID pagoId = registrar(dsl, entrada, obligacion, PagoEnProcesoRepositorio.EN_PROCESO, ahora, ctx);
        avisar(dsl, pagoId, obligacion, entrada, obligacion.estado(), ctx);
        // Regla 90.2.1: solo identificadores.
        BITACORA.info("CU-21 · Pago con saldo en proceso: pago={}, obligacion={}", pagoId, obligacion.id());
        return new SalidaCobro(
                pagoId,
                obligacion.id(),
                obligacion.estado(),
                obligacion.saldo().pendiente(),
                true,
                PagoEnProcesoRepositorio.EN_PROCESO);
    }

    UUID registrar(
            DSLContext dsl,
            EntradaCobro entrada,
            Obligacion obligacion,
            String estado,
            OffsetDateTime ahora,
            ContextoSesion ctx) {
        return pagos.registrar(
                dsl,
                obligacion.id(),
                entrada.proveedorId(),
                entrada.monto(),
                entrada.comision(),
                entrada.monto().menos(entrada.comision()),
                entrada.canal(),
                entrada.referenciaProveedor(),
                entrada.claveIdempotencia(),
                // El actor de sistema (pago automatico, H3.S1.M4) no es una fila de identidad.usuario: la FK exige
                // NULL.
                ctx.esSistema() ? Optional.empty() : Optional.of(ctx.usuarioId()),
                estado,
                ahora);
    }

    void avisar(
            DSLContext dsl,
            UUID pagoId,
            Obligacion obligacion,
            EntradaCobro entrada,
            String estado,
            ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                AvisoDeAporteCobrado.de(
                        pagoId,
                        obligacion,
                        entrada,
                        estado,
                        "RECARGO_MORA".equals(obligacion.tipo())
                                ? obligaciones.fondoNoAlcanzo(dsl, obligacion.id())
                                : Optional.empty(),
                        ctx));
    }
}
