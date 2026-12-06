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
 * no se entrega nada. Pero «no pude preguntar» no es «sin acceso»: {@link #consultar} los distingue.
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

    /**
     * Pregunta al puerto y distingue «sin acceso» (confirmado) de «no pude preguntar» (R0 de #642, hallazgo 7): una
     * caida breve de L1 no puede tratarse como perdida de acceso, porque 4403 le dice a la app que no reconecte.
     * Las dos fallan cerrado: ninguna entrega nada.
     */
    public Veredicto consultar(UUID usuarioId, UUID conversacionId) {
        AccesoAConversaciones puerto = acceso.getIfAvailable();
        if (puerto == null) {
            return Veredicto.SIN_RESPUESTA;
        }
        try {
            return puerto.ladoDe(usuarioId, conversacionId).map(Veredicto::con).orElse(Veredicto.SIN_ACCESO);
        } catch (RuntimeException caido) {
            return Veredicto.SIN_RESPUESTA;
        }
    }

    /** El lado, o vacio si no tiene acceso o el puerto no respondio (falla cerrado). */
    public Optional<Lado> ladoDe(UUID usuarioId, UUID conversacionId) {
        return consultar(usuarioId, conversacionId).lado();
    }

    /** Los socios cuyos chats atiende la persona hoy (ADMIN o ATENCION activo); vacio si la replica no responde. */
    public List<UUID> sociosQueAtiende(UUID usuarioId) {
        return sociosVigentes(usuarioId).orElse(List.of());
    }

    /** Como {@link #sociosQueAtiende}, pero vacio si NO se pudo preguntar (para no borrar lo que ya se sabia). */
    public Optional<List<UUID>> sociosVigentes(UUID usuarioId) {
        MiembrosDelSocio puerto = miembros.getIfAvailable();
        if (puerto == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(List.copyOf(puerto.sociosQueAtiende(usuarioId)));
        } catch (RuntimeException caido) {
            return Optional.empty();
        }
    }

    /** Lo que respondio el puerto de acceso: con lado, sin acceso confirmado, o sin respuesta (caido o ausente). */
    public record Veredicto(Optional<Lado> lado, boolean respondio) {
        static final Veredicto SIN_ACCESO = new Veredicto(Optional.empty(), true);
        static final Veredicto SIN_RESPUESTA = new Veredicto(Optional.empty(), false);

        static Veredicto con(Lado lado) {
            return new Veredicto(Optional.of(lado), true);
        }
    }
}
