package bo.aportaya.conversaciones.aplicacion;

import bo.aportaya.conversaciones.dominio.Lado;
import java.util.Optional;
import java.util.UUID;

/**
 * La autorizacion por objeto de una conversacion (regla 98.6, 90.1.3): de que lado esta la persona, o vacio si no
 * participa (el que llama responde 404 o no suscribe el socket). La implementa el lote L1 sobre
 * {@code conversacion} y {@link bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio}; la usa tambien el
 * lote L2 para {@code autenticar}/{@code reanudar} del WebSocket.
 */
public interface AccesoAConversaciones {

    Optional<Lado> ladoDe(UUID actor, UUID conversacionId);
}
