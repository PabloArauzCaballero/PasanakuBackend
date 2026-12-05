package bo.aportaya.notificaciones.dominio.puertos;

/**
 * El dueño contestó, pero lo que contestó no cumple el pacto (campo obligatorio ausente, importe negativo o con más de
 * dos decimales, moneda que el sistema no opera, o un dato que contradice al evento). Reintentar no lo arregla: es
 * {@link IllegalArgumentException} para que la plataforma lo mande a la cola muerta sin reintentos, desde donde se
 * reprocesa cuando el productor se corrige. No se completa ni se adivina lo que el dueño no dijo.
 */
public final class RespuestaFueraDeContrato extends IllegalArgumentException {

    public RespuestaFueraDeContrato(String destino, String motivo) {
        super("La respuesta de " + destino + " no cumple el pacto: " + motivo);
    }
}
