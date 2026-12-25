package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * El pedido de aviso por correo de un hecho de acceso ({@code identidad.aviso_de_acceso_solicitado}, forma v1), en la
 * misma transaccion que el hecho. Una sola pieza para que todos los hechos avisen a las mismas personas (ADR-095).
 *
 * <p>Se enteran quienes administran y vigilan los accesos, ademas del afectado cuando corresponde. El evento lleva
 * identificadores: la direccion la resuelve {@code notificaciones} por el canal verificado.
 */
final class AvisoDeAcceso {

    static final String TIPO = "identidad.aviso_de_acceso_solicitado";
    static final String VERSION = "1";

    /** El evento notificable del catalogo que este pedido dispara. */
    static final String EVENTO_NOTIFICABLE = "ACCESO_DE_OPERADOR_CAMBIADO";

    /** El NOMBRE del canal, no una direccion. */
    static final String CANAL = "CORREO";

    /** Superusuarios de Sistemas, Seguridad y Cumplimiento: se enteran de todo hecho de acceso. */
    static final Set<String> ROLES_QUE_SE_ENTERAN =
            Set.of("SUPER_ADMIN", "ADMIN_PLATAFORMA", "SYSTEMS_ADMIN", "RESPONSABLE_SEGURIDAD", "OFICIAL_CUMPLIMIENTO");

    /** El consumidor rechaza un pedido con mas destinatarios: se parte en varios. */
    static final int DESTINATARIOS_POR_PEDIDO = 50;

    private final Outbox outbox;
    private final GobiernoDeAccesosRepositorio gobierno;

    AvisoDeAcceso(Outbox outbox, GobiernoDeAccesosRepositorio gobierno) {
        this.outbox = outbox;
        this.gobierno = gobierno;
    }

    /**
     * @param sujeto de quien trata el hecho; va como identificador en el evento
     * @param ademas a quien se avisa por fuera de los roles que se enteran siempre (el propio operador afectado)
     */
    void pedir(
            DSLContext dsl,
            String accion,
            String eventoOrigen,
            UUID sujeto,
            Optional<UUID> ademas,
            UUID correlacion,
            OffsetDateTime ahora) {
        Set<String> destinatarios = new LinkedHashSet<>();
        ademas.ifPresent(persona -> destinatarios.add(persona.toString()));
        gobierno.titularesVigentesDeAlgunRol(dsl, ROLES_QUE_SE_ENTERAN, ahora)
                .forEach(persona -> destinatarios.add(persona.toString()));
        List<String> todos = new ArrayList<>(destinatarios);
        for (int desde = 0; desde < todos.size(); desde += DESTINATARIOS_POR_PEDIDO) {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            TIPO,
                            "usuario",
                            sujeto,
                            Map.of(
                                    "version", VERSION,
                                    "eventoNotificable", EVENTO_NOTIFICABLE,
                                    "eventoOrigen", eventoOrigen,
                                    "accion", accion,
                                    "afectadoId", sujeto.toString(),
                                    "canal", CANAL,
                                    "destinatarios",
                                            List.copyOf(todos.subList(
                                                    desde, Math.min(todos.size(), desde + DESTINATARIOS_POR_PEDIDO)))),
                            correlacion));
        }
    }
}
