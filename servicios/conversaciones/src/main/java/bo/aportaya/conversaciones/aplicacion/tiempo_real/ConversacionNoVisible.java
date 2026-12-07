package bo.aportaya.conversaciones.aplicacion.tiempo_real;

/** La conversacion no existe o la persona no participa: 404 igual en los dos casos (BOLA, regla 90.1.3). */
public class ConversacionNoVisible extends RuntimeException {

    public ConversacionNoVisible() {
        super("La conversacion no existe");
    }
}
