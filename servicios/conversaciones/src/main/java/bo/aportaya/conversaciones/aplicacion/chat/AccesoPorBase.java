package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.AccesoAConversaciones;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.chat.ConversacionDelChat;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio;
import bo.aportaya.conversaciones.infraestructura.chat.ConversacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@link AccesoAConversaciones}: la autorizacion por objeto de TODA operacion del chat (regla 90.1.3, 98.6). Del lado
 * CLIENTE esta solo el cliente de la conversacion; del lado SOCIO, solo un miembro ACTIVO con rol ADMIN o ATENCION
 * (D14). Cualquier otra persona recibe 404 sin contar por que.
 */
@Service
public class AccesoPorBase implements AccesoAConversaciones {

    /** La conversacion vista por quien participa, y de que lado. */
    public record Participacion(ConversacionDelChat conversacion, Lado lado) {}

    private final DSLContext dsl;
    private final ConversacionRepositorio conversaciones;
    private final MiembrosDelSocio miembros;
    private final TransactionTemplate transaccion;

    public AccesoPorBase(
            DSLContext dsl,
            ConversacionRepositorio conversaciones,
            MiembrosDelSocio miembros,
            PlatformTransactionManager transacciones) {
        this.dsl = dsl;
        this.conversaciones = conversaciones;
        this.miembros = miembros;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    @Override
    public Optional<Lado> ladoDe(UUID actor, UUID conversacionId) {
        return transaccion.execute(t -> Datos.comoSistema(
                dsl, () -> conversaciones.ver(dsl, conversacionId).flatMap(c -> lado(c, actor))));
    }

    /** Dentro de la transaccion del caso de uso: la conversacion y el lado, o 404. */
    public Participacion exigir(DSLContext dsl, UUID actor, UUID conversacionId) {
        return conversaciones
                .ver(dsl, conversacionId)
                .flatMap(c -> lado(c, actor).map(l -> new Participacion(c, l)))
                .orElseThrow(ErroresDelChat::noEncontrado);
    }

    /** Igual, con la conversacion bloqueada ({@code FOR UPDATE}) para asignar secuencia o version. */
    public Participacion exigirBloqueando(DSLContext dsl, UUID actor, UUID conversacionId) {
        return conversaciones
                .bloquear(dsl, conversacionId)
                .flatMap(c -> lado(c, actor).map(l -> new Participacion(c, l)))
                .orElseThrow(ErroresDelChat::noEncontrado);
    }

    /** CU-155: solo ADMIN o ATENCION activos del socio; el cliente, VENTAS o un extrano reciben 404. */
    public void exigirQueAtiende(UUID actor, UUID socioId) {
        if (!atiende(socioId, actor)) {
            throw ErroresDelChat.noEncontrado();
        }
    }

    public boolean esMiembro(UUID socioId, UUID actor) {
        return miembros.rolActivo(socioId, actor).isPresent();
    }

    private Optional<Lado> lado(ConversacionDelChat c, UUID actor) {
        if (c.clienteId().equals(actor)) {
            return Optional.of(Lado.CLIENTE);
        }
        return atiende(c.socioId(), actor) ? Optional.of(Lado.SOCIO) : Optional.empty();
    }

    private boolean atiende(UUID socioId, UUID actor) {
        return miembros.rolActivo(socioId, actor).map(RolDeSocio::atiendeChats).orElse(false);
    }
}
