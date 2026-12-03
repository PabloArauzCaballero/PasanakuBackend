package bo.aportaya.notificaciones.dominio.puertos;

/**
 * El servicio dueño del dato no contestó (red, tiempo máximo, 5xx, circuito abierto, credencial de servicio ausente o
 * rechazada). Es REINTENTABLE a propósito: no es {@link IllegalArgumentException}, que la plataforma manda directo a la
 * cola muerta. Un consumidor de Kafka lo deja reintentar con espera y, agotado, en la {@code .DLT} reprocesable; el
 * trabajo de recordatorios lo deja para la próxima vuelta. Nunca se inventa el dato que faltó (regla 98.2.4).
 *
 * <p>El mensaje lleva solo el destino y la causa técnica: ni el cuerpo ni identificadores de personas (regla 90.2.1).
 */
public final class DuenoNoDisponible extends IllegalStateException {

    public DuenoNoDisponible(String destino, String causa) {
        super("El servicio " + destino + " no esta disponible: " + causa);
    }
}
