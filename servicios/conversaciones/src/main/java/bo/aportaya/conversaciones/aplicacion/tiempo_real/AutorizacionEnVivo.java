package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.AccesoAConversaciones;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * La autorizacion por conversacion del canal en vivo (R0 H-7, ADR-071 §2): cada marco C→S y cada evento S→C se
 * autoriza en ese momento con los puertos congelados que implementa L1 ({@link AccesoAConversaciones}) y la replica de
 * miembros ({@link MiembrosDelSocio}).
 *
 * <p><b>Falla cerrado</b>: sin implementacion de los puertos (L1 todavia no esta en el contexto) o si el puerto falla,
 * la respuesta es «sin acceso». Un socket que no puede preguntar no entrega nada.
 */
@Service
public class AutorizacionEnVivo {

    private final ObjectProvider<AccesoAConversaciones> acceso;
    private final ObjectProvider<MiembrosDelSocio> miembros;

    public AutorizacionEnVivo(ObjectProvider<AccesoAConversaciones> acceso, ObjectProvider<MiembrosDelSocio> miembros) {
        this.acceso = acceso;
        this.miembros = miembros;
    }

    /** Hay implementacion de los puertos de L1: sin ella el socket cierra 1011 al autenticar. */
    public boolean disponible() {
        return acceso.getIfAvailable() != null;
    }

    public Optional<Lado> ladoDe(UUID usuarioId, UUID conversacionId) {
        AccesoAConversaciones puerto = acceso.getIfAvailable();
        if (puerto == null) {
            return Optional.empty();
        }
        try {
            return puerto.ladoDe(usuarioId, conversacionId);
        } catch (RuntimeException caido) {
            return Optional.empty();
        }
    }

    /** Los socios cuyos chats atiende la persona hoy (ADMIN o ATENCION activo); vacio si la replica no responde. */
    public List<UUID> sociosQueAtiende(UUID usuarioId) {
        MiembrosDelSocio puerto = miembros.getIfAvailable();
        if (puerto == null) {
            return List.of();
        }
        try {
            return List.copyOf(puerto.sociosQueAtiende(usuarioId));
        } catch (RuntimeException caido) {
            return List.of();
        }
    }
}
