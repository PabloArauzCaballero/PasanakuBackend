package bo.aportaya.conversaciones.web.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.AutorizacionEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153ListarEventos;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.ConversacionNoVisible;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.EventoEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.FueraDelFeed;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;

/**
 * Los sockets abiertos en esta replica y la entrega de eventos a cada uno (CU-153 fan-out, ADR-071 §4).
 *
 * <p>Cada evento se autoriza en el momento de salir, para esa persona (R0 H-7): si perdio el acceso (miembro
 * desactivado o pasado a VENTAS) el evento no sale, la conversacion deja de seguirse y, si no le queda ninguna, el
 * socket se cierra con 4403. El contenido sale del feed de la base, nunca del mensaje de Kafka.
 */
@Component
public class SocketsEnVivo implements DifusionEnVivo {

    private static final Logger BITACORA = LoggerFactory.getLogger(SocketsEnVivo.class);
    private static final String ROL = "PARTICIPANTE";

    private final Collection<ConexionEnVivo> abiertas = ConcurrentHashMap.newKeySet();
    private final AutorizacionEnVivo autorizacion;
    private final CU153ListarEventos feed;
    private final int maximoPorReanudacion;
    private final int maximoPorUsuario;
    private final Duration toleranciaCaida;

    public SocketsEnVivo(
            AutorizacionEnVivo autorizacion,
            CU153ListarEventos feed,
            @Value("${aportaya.conversaciones.tiempo-real.max-eventos-por-reanudacion}") int maximoPorReanudacion,
            @Value("${aportaya.conversaciones.tiempo-real.max-conexiones-por-usuario:10}") int maximoPorUsuario,
            // Cuanto se tolera que el puerto de acceso de L1 no responda antes de cerrar con 1011 (hallazgo 7 de R0).
            @Value("${aportaya.conversaciones.tiempo-real.tolerancia-caida-acceso:PT30S}") Duration toleranciaCaida) {
        this.autorizacion = autorizacion;
        this.feed = feed;
        this.maximoPorReanudacion = maximoPorReanudacion;
        this.maximoPorUsuario = maximoPorUsuario;
        this.toleranciaCaida = toleranciaCaida;
    }

    void abrir(ConexionEnVivo conexion) {
        abiertas.add(conexion);
    }

    void cerrar(ConexionEnVivo conexion) {
        abiertas.remove(conexion);
    }

    /** Tope de sockets autenticados por persona en esta replica (4429). */
    boolean admite(UUID usuarioId) {
        return abiertas.stream().filter(c -> usuarioId.equals(c.usuarioId())).count() < maximoPorUsuario;
    }

    int cantidad() {
        return abiertas.size();
    }

    Collection<ConexionEnVivo> abiertas() {
        return abiertas;
    }

    @Override
    public void alPublicarse(UUID conversacionId, long version, UUID clienteId, UUID socioId) {
        for (ConexionEnVivo conexion : abiertas) {
            if (conexion.autenticada()
                    && conexion.ambito() == AmbitoDeBoleto.CHAT
                    && conexion.candidata(conversacionId, clienteId, socioId)) {
                entregar(conexion, conversacionId, version);
            }
        }
    }

    /** Un evento a un socket, autorizado ahora; un hueco respecto de lo ya enviado se rellena desde el feed. */
    void entregar(ConexionEnVivo conexion, UUID conversacionId, long version) {
        synchronized (conexion) {
            AutorizacionEnVivo.Veredicto acceso = autorizacion.consultar(conexion.usuarioId(), conversacionId);
            if (!acceso.respondio()) {
                // No se entrega y la conversacion se sigue: al volver, la reanudacion rellena el hueco (hallazgo 7).
                sinRespuesta(conexion);
                return;
            }
            conexion.accesoRespondio();
            Optional<Lado> lado = acceso.lado();
            if (lado.isEmpty()) {
                perderAcceso(conexion, conversacionId);
                return;
            }
            Optional<Long> ultima = conexion.ultima(conversacionId);
            if (ultima.isPresent() && version <= ultima.get()) {
                return;
            }
            if (ultima.isPresent() && version > ultima.get() + 1) {
                reanudar(conexion, conversacionId, ultima.get());
                return;
            }
            feed.uno(contexto(conexion), conversacionId, version, conexion.usuarioId(), lado.get())
                    .ifPresent(e -> enviar(conexion, e));
        }
    }

    /** Los eventos posteriores a {@code desde}, en orden; fuera del feed → {@code resincronizar}. */
    void reanudar(ConexionEnVivo conexion, UUID conversacionId, long desde) {
        synchronized (conexion) {
            long posicion = desde;
            try {
                while (true) {
                    var pagina = feed.listar(contexto(conexion), conversacionId, posicion, maximoPorReanudacion);
                    if (pagina.eventos().isEmpty()) {
                        conexion.seguir(conversacionId, Math.min(posicion, pagina.ultimaVersion()));
                        return;
                    }
                    for (EventoEnVivo e : pagina.eventos()) {
                        enviar(conexion, e);
                        posicion = e.version();
                    }
                    if (posicion >= pagina.ultimaVersion()) {
                        return;
                    }
                }
            } catch (FueraDelFeed fuera) {
                conexion.enviar(Marcos.resincronizar(conversacionId));
            } catch (ConversacionNoVisible ajena) {
                if (!autorizacion
                        .consultar(conexion.usuarioId(), conversacionId)
                        .respondio()) {
                    // No era ajena: el puerto de acceso no respondio (hallazgo 7). Se sigue desde donde quedo para
                    // que el proximo evento autorizado rellene el hueco; cada evento se vuelve a autorizar al salir.
                    conexion.seguir(conversacionId, posicion);
                    sinRespuesta(conexion);
                    return;
                }
                // Una conversacion ajena en «reanudar» se ignora sin decir por que (BOLA).
                BITACORA.debug("reanudar ignorado en el socket {}", conexion.id());
            }
        }
    }

    /** {@code escribiendo} a los sockets de esta replica que siguen la conversacion y la pueden ver hoy. */
    void escribiendo(ConexionEnVivo origen, UUID conversacionId, Lado lado) {
        for (ConexionEnVivo conexion : abiertas) {
            if (conexion == origen
                    || !conexion.autenticada()
                    || conexion.usuarioId().equals(origen.usuarioId())
                    || conexion.ultima(conversacionId).isEmpty()) {
                continue;
            }
            if (autorizacion.ladoDe(conexion.usuarioId(), conversacionId).isPresent()) {
                conexion.enviar(Marcos.escribiendo(conversacionId, lado.name()));
            }
        }
    }

    /** Revalidacion periodica del acceso: lo que se perdio deja de seguirse (y sin nada, 4403). */
    void revisarAcceso(ConexionEnVivo conexion) {
        if (conexion.ambito() != AmbitoDeBoleto.CHAT) {
            // Soporte: el aviso no lleva contenido y el permiso se valida en cada lectura REST (ADR-075 §3).
            return;
        }
        autorizacion.sociosVigentes(conexion.usuarioId()).ifPresent(conexion::socios);
        for (UUID conversacionId : conexion.seguidas()) {
            AutorizacionEnVivo.Veredicto acceso = autorizacion.consultar(conexion.usuarioId(), conversacionId);
            if (!acceso.respondio()) {
                sinRespuesta(conexion);
                return;
            }
            conexion.accesoRespondio();
            if (acceso.lado().isEmpty()) {
                perderAcceso(conexion, conversacionId);
            }
        }
    }

    /** El puerto de acceso no respondio: se tolera {@code tolerancia-caida-acceso}; despues, 1011 (reconecta sola). */
    private void sinRespuesta(ConexionEnVivo conexion) {
        if (conexion.caidaPersistente(Instant.now(), toleranciaCaida)) {
            BITACORA.warn("socket {} sin respuesta del puerto de acceso: cierre 1011", conexion.id());
            conexion.cerrar(CloseStatus.SERVER_ERROR);
        }
    }

    private void perderAcceso(ConexionEnVivo conexion, UUID conversacionId) {
        if (conexion.dejarDeSeguir(conversacionId)) {
            BITACORA.info("socket {} sin conversaciones visibles: cierre 4403", conexion.id());
            conexion.cerrar(ConexionEnVivo.SIN_ACCESO);
        }
    }

    private static void enviar(ConexionEnVivo conexion, EventoEnVivo evento) {
        conexion.enviar(Marcos.evento(evento));
        conexion.seguir(evento.conversacionId(), evento.version());
    }

    private static ContextoSesion contexto(ConexionEnVivo conexion) {
        return ContextoSesion.de(conexion.usuarioId(), ROL, new Traza(conexion.correlacion()));
    }

    /** Al apagar la replica: 1001, el cliente reconecta ya con boleto nuevo (tiempo-real-v1.md). */
    void apagar() {
        abiertas.forEach(c -> c.cerrar(CloseStatus.GOING_AWAY));
        abiertas.clear();
        BITACORA.info("sockets cerrados por apagado: {}", Instant.now());
    }
}
