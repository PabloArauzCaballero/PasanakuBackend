package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes.Impedimento;
import bo.aportaya.nucleofinanciero.infraestructura.PagosSinReversaDirectaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 132 · que transacciones reversa una persona a mano (CU-14 por la ruta). La de una compra entregada se registra en soporte;
 * la de un pago con QR esta apagada hasta que se decida como se hace. Vale al pedir y al autorizar: una solicitud de antes
 * tampoco se ejecuta, pero se puede rechazar. La de una cuota pagada con QR tambien esta apagada, con su propio interruptor: falta
 * registrar que la persona vuelve a deberla y decidir a donde vuelve la plata.
 *
 * <p>Es una puerta de la ruta, no del reverso: {@link CU14ReversarTransaccion} sigue sabiendo reversarlas, porque lo va a usar la
 * reversa que nazca de un reclamo resuelto a favor, cuando ese reclamo exista.
 */
@Service
public class ReversaDirecta {

    private final Datos datos;
    private final PagosSinReversaDirectaRepositorio pagos;
    private final boolean pagoConQrHabilitado;
    private final boolean cuotaConQrHabilitada;

    public ReversaDirecta(
            Datos datos,
            PagosSinReversaDirectaRepositorio pagos,
            @Value("${aportaya.reversos.pago-con-qr.habilitado}") boolean pagoConQrHabilitado,
            @Value("${aportaya.reversos.cuota-con-qr.habilitado}") boolean cuotaConQrHabilitada) {
        this.datos = datos;
        this.pagos = pagos;
        this.pagoConQrHabilitado = pagoConQrHabilitado;
        this.cuotaConQrHabilitada = cuotaConQrHabilitada;
    }

    @Transactional(readOnly = true)
    public void exigirPermitida(UUID transaccionId, ContextoSesion ctx) {
        switch (datos.conContexto(ctx, dsl -> cerrada(dsl, transaccionId)).orElse(null)) {
            case null -> {}
            case COMPRA_ENTREGADA ->
                throw new ErrorDeNegocio(
                        CodigoError.de(14, 11),
                        "Es el pago de una compra ya entregada y no se reversa desde aca: registra el caso en Soporte. No se movio nada.");
            case PAGO_CON_QR ->
                throw new ErrorDeNegocio(
                        CodigoError.de(14, 12), "Los pagos con QR todavia no se reversan. No se movio nada.");
            case CUOTA_CON_QR ->
                throw new ErrorDeNegocio(
                        CodigoError.de(14, 13),
                        "Todavia no se puede reversar una cuota pagada con QR: abri un caso para Finanzas. No se movio nada.");
            default -> throw new IllegalStateException("motivo que no es de la transaccion");
        }
    }

    /** Por que esa transaccion no se reversa a mano, o vacio si se puede. */
    Optional<Impedimento> cerrada(DSLContext dsl, UUID transaccionId) {
        if (pagos.esCompraEntregada(dsl, transaccionId)) {
            return Optional.of(Impedimento.COMPRA_ENTREGADA);
        }
        if (!cuotaConQrHabilitada && pagos.esCuotaConQr(dsl, transaccionId)) {
            return Optional.of(Impedimento.CUOTA_CON_QR);
        }
        return !pagoConQrHabilitado && pagos.esPagoConQr(dsl, transaccionId)
                ? Optional.of(Impedimento.PAGO_CON_QR)
                : Optional.empty();
    }
}
