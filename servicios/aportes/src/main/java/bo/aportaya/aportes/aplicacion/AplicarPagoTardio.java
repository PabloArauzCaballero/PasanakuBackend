package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.AplicacionDelPagoTardio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * F3.S1.M6 · decide el reparto de un pago posterior al corte. Pregunta la deuda con el fondo a su dueño; si no
 * responde, FALLA CERRADO (AP-CU21-07, reintentable): ni se asume «no debe» ni se deja el dinero sin destino.
 *
 * <p>Esta clase calcula el reparto; el asiento y el abono a la deuda los ejecutan {@code nucleo-financiero} y
 * {@code garantia} con su propia clave de idempotencia (el pago ya la trae). Falta conectarla al cobro por orden.
 */
@Service
public class AplicarPagoTardio {

    private final DeudaConElFondo deudas;

    public AplicarPagoTardio(DeudaConElFondo deudas) {
        this.deudas = deudas;
    }

    public AplicacionDelPagoTardio.Reparto ejecutar(UUID participanteId, Dinero pago, Dinero cuotaPendiente) {
        Dinero deuda;
        try {
            deuda = deudas.deudaConElFondo(participanteId, pago.moneda()).orElse(null);
        } catch (RuntimeException noSePudo) {
            deuda = null;
        }
        if (deuda == null) {
            throw new ErrorDeNegocio(CodigoError.de(21, 7), "No pudimos verificar ese dato: intentalo de nuevo.");
        }
        return AplicacionDelPagoTardio.repartir(pago, deuda, cuotaPendiente);
    }
}
