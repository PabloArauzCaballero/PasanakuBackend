package bo.aportaya.conversaciones.dominio.puertos;

import java.util.UUID;

/**
 * Si la operacion que la persona adjunto a su ticket es suya. Lo sabe el servicio dueno de cada operacion (regla
 * 98.1.1). Nunca falla: si no lo puede confirmar, la respuesta es {@code false} y el operador la ve «sin verificar».
 */
public interface OperacionesDeLaPersona {

    /** @param tipo MOVIMIENTO, GRUPO o COMPRA */
    boolean confirma(String tipo, UUID id, UUID persona);
}
