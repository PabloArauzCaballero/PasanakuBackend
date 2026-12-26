package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * El pedido de aviso por correo de un hecho de acceso ({@code identidad.aviso_de_acceso_solicitado}, forma v1), en la
 * misma transaccion que el hecho. Una sola pieza para que todos los hechos avisen a las mismas personas (ADR-095).
 *
 * <p>Se enteran quienes administran y vigilan los accesos, ademas del afectado cuando corresponde. El evento lleva
 * identificadores: la direccion la resuelve {@code notificaciones} por el canal verificado.
 */
@Component
public class AvisoDeAcceso {

    static final String TIPO = "identidad.aviso_de_acceso_solicitado";
    static final String VERSION = "1";

    /** El evento notificable del catalogo que este pedido dispara. */
    static final String EVENTO_NOTIFICABLE = "ACCESO_DE_OPERADOR_CAMBIADO";

    /** El NOMBRE del canal, no una direccion. */
    static final String CANAL = "CORREO";

    /** Superusuarios de Sistemas, Seguridad y Cumplimiento: se enteran de todo hecho de acceso. */
    static final Set<String> ROLES_QUE_SE_ENTERAN =
            Set.of("SUPER_ADMIN", "ADMIN_PLATAFORMA", "SYSTEMS_ADMIN", "RESPONSABLE_SEGURIDAD", "OFICIAL_CUMPLIMIENTO");

    /** De esos, los que administran Sistemas y Seguridad: sin ninguno activo, el pedido del usuario no se cumple. */
    static final Set<String> SUPERUSUARIOS =
            Set.of("SUPER_ADMIN", "ADMIN_PLATAFORMA", "SYSTEMS_ADMIN", "RESPONSABLE_SEGURIDAD");

    /** Cuantos hechos de acceso no tuvieron a que superusuario avisar. Distinto de cero es una alarma. */
    static final String METRICA_SIN_SUPERUSUARIO = "identidad.avisos.sin_superusuario";

    private static final Logger BITACORA = LoggerFactory.getLogger(AvisoDeAcceso.class);

    /** El consumidor rechaza un pedido con mas destinatarios: se parte en varios. */
    static final int DESTINATARIOS_POR_PEDIDO = 50;

    private final Outbox outbox;
    private final MeterRegistry metricas;
    private final GobiernoDeAccesosRepositorio gobierno = new GobiernoDeAccesosRepositorio();

    public AvisoDeAcceso(Outbox outbox, MeterRegistry metricas) {
        this.outbox = outbox;
        this.metricas = metricas;
    }

    /** El hecho y su aviso salen por el mismo outbox. */
    Outbox outbox() {
        return outbox;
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
        if (gobierno.titularesVigentesDeAlgunRol(dsl, SUPERUSUARIOS, ahora).isEmpty()) {
            // El hecho no se frena: podria ser la baja urgente de quien abusa. Pero no puede pasar en silencio.
            BITACORA.error("Aviso de seguridad sin superusuario activo a quien avisar: accion={}", accion);
            contarSinSuperusuario();
        }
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

    /** Medir nunca interrumpe el hecho: si la metrica falla queda el registro y el acto sigue. */
    private void contarSinSuperusuario() {
        try {
            metricas.counter(METRICA_SIN_SUPERUSUARIO).increment();
        } catch (RuntimeException e) {
            BITACORA.error("No se pudo contar el aviso sin superusuario; el hecho sigue", e);
        }
    }
}
