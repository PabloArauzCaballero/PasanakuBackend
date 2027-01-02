package bo.aportaya.identidad.infraestructura.adaptadores.whatsapp;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;

/** El interruptor apagado: no sale ninguna llamada. */
public final class WhatsAppApagadoAdaptador implements CodigoPorWhatsApp {

    @Override
    public boolean habilitado() {
        return false;
    }

    @Override
    public Envio enviar(String telefonoE164) {
        return Envio.noDisponible();
    }

    @Override
    public Comprobacion comprobar(String telefonoE164, String codigo) {
        return Comprobacion.NO_DISPONIBLE;
    }
}
