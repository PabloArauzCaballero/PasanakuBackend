package bo.aportaya.identidad;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * DOBLE declarado (regla 65) de la pasarela de WhatsApp: guarda el codigo en memoria, como ella, y lo gasta al primer
 * acierto. No manda nada a nadie. El contrato contra la pasarela real se prueba en el workflow `otp-whatsapp`.
 */
final class PasarelaEnMemoria implements CodigoPorWhatsApp {

    static final String CODIGO = "123456";

    private final Map<String, String> codigos = new ConcurrentHashMap<>();
    final AtomicInteger envios = new AtomicInteger();
    final AtomicInteger comprobaciones = new AtomicInteger();
    volatile Envio proximoEnvio;
    volatile boolean caida;
    volatile boolean apagada;
    volatile boolean comprobadaEnTransaccion;

    @Override
    public boolean habilitado() {
        return !apagada;
    }

    @Override
    public Envio enviar(String telefono) {
        envios.incrementAndGet();
        if (caida) {
            return Envio.noDisponible();
        }
        if (proximoEnvio != null && proximoEnvio.estado() == Envio.Estado.INCIERTO) {
            // Lento, no perdido: el mensaje sale igual.
            codigos.put(telefono, CODIGO);
        }
        if (proximoEnvio != null) {
            return proximoEnvio;
        }
        codigos.put(telefono, CODIGO);
        return Envio.enviado(600);
    }

    @Override
    public Comprobacion comprobar(String telefono, String codigo) {
        comprobaciones.incrementAndGet();
        comprobadaEnTransaccion |= TransactionSynchronizationManager.isActualTransactionActive();
        if (caida) {
            return Comprobacion.NO_DISPONIBLE;
        }
        String guardado = codigos.get(telefono);
        if (guardado == null) {
            return Comprobacion.YA_NO_SIRVE;
        }
        if (!guardado.equals(codigo)) {
            return Comprobacion.INCORRECTO;
        }
        return codigos.remove(telefono, guardado) ? Comprobacion.CORRECTO : Comprobacion.YA_NO_SIRVE;
    }

    /** Un reinicio pierde todos los codigos vivos. */
    void reiniciar() {
        codigos.clear();
    }

    void limpiar() {
        codigos.clear();
        envios.set(0);
        comprobaciones.set(0);
        comprobadaEnTransaccion = false;
        proximoEnvio = null;
        caida = false;
        apagada = false;
    }
}
