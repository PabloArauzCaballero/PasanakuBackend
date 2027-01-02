package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * El proveedor push por omision mientras no existan los proyectos de FCM/APNs (A4): acepta y deja constancia, sin
 * salir a la red — igual que {@code MensajeriaSimulada} para los demas canales. No loguea el token ni la clave
 * (regla 90.2.1): el envio ya queda rastreado por su id en CU-83.
 */
public class ProveedorDePushSimulado implements ProveedorDePush {

    private static final Logger LOG = LoggerFactory.getLogger(ProveedorDePushSimulado.class);

    @Override
    public boolean simulado() {
        return true;
    }

    @Override
    public Entrega entregar(String tokenDispositivo, String claveIdempotencia, AvisoPush aviso) {
        LOG.info("push simulado aceptado");
        return Entrega.entregado("SIM-PUSH-" + claveIdempotencia);
    }
}
