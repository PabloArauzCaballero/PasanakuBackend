package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.PagosSinReversaDirectaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 132 · que transacciones reversa una persona a mano (CU-14 por la ruta). La de una compra entregada se registra en soporte;
 * la de un pago con QR esta apagada hasta que se decida como se hace. Vale al pedir y al autorizar: una solicitud de antes
 * tampoco se ejecuta, pero se puede rechazar.
 *
 * <p>Es una puerta de la ruta, no del reverso: {@link CU14ReversarTransaccion} sigue sabiendo reversarlas, porque lo va a usar la
 * reversa que nazca de un reclamo resuelto a favor, cuando ese reclamo exista.
 */
@Service
public class ReversaDirecta {

    private final Datos datos;
    private final PagosSinReversaDirectaRepositorio pagos;
    private final boolean pagoConQrHabilitado;

    public ReversaDirecta(
            Datos datos,
            PagosSinReversaDirectaRepositorio pagos,
            @Value("${aportaya.reversos.pago-con-qr.habilitado}") boolean pagoConQrHabilitado) {
        this.datos = datos;
        this.pagos = pagos;
        this.pagoConQrHabilitado = pagoConQrHabilitado;
    }

    @Transactional(readOnly = true)
    public void exigirPermitida(UUID transaccionId, ContextoSesion ctx) {
        if (datos.conContexto(ctx, dsl -> pagos.esCompraEntregada(dsl, transaccionId))) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 11),
                    "Es el pago de una compra ya entregada y no se reversa desde aca: registra el caso en Soporte. No se movio nada.");
        }
        if (!pagoConQrHabilitado && datos.conContexto(ctx, dsl -> pagos.esPagoConQr(dsl, transaccionId))) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 12), "Los pagos con QR todavia no se reversan. No se movio nada.");
        }
    }
}
