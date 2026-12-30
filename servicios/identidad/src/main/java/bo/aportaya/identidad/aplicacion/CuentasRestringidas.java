package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PuedeAutenticarse;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dice hasta donde puede entrar una persona despues de una medida de CU-134 ({@code identidad.cuenta_restringida}). Nadie puede
 * contarle un plazo a quien no se entero o no tiene como responder (regla 91.4): {@code notificaciones} lo usa para saber si un
 * aviso guardado en la bandeja prueba algo, y {@code garantia} para frenar el plazo mientras no pueda entrar.
 *
 * <p>Sale con el cambio de estado y en su transaccion. Una vez por dia, y al arrancar, se repiten las que siguen
 * restringidas y las que volvieron hace poco: cubre las medidas anteriores a este evento y el aviso que se haya perdido. Sin
 * lo segundo, el plazo de quien ya volvio quedaria frenado para siempre. Repetirlo no cambia nada del otro lado.
 */
@Service
public class CuentasRestringidas {

    static final String EVENTO = "identidad.cuenta_restringida";
    /** Si identidad le permite sacar dinero. Lo suman nucleo-financiero y entregas a lo que decide cumplimiento; nunca dice por que. */
    static final String SALIDAS = "identidad.salidas_actualizadas";

    private final Datos datos;
    private final Outbox outbox;

    public CuentasRestringidas(Datos datos, Outbox outbox) {
        this.datos = datos;
        this.outbox = outbox;
    }

    /** @return el ultimo id de la tanda, o vacio si no queda ninguna */
    @Transactional
    public Optional<UUID> repetirTanda(UUID desde, int tanda, Duration volvieronHace, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            // Con la fila tomada: una revocacion simultanea espera y su aviso sale despues de este, con hora posterior.
            var cuentas = dsl.fetch(
                    """
                    SELECT u.id, u.estado FROM identidad.usuario u
                     WHERE u.id > ?
                       AND EXISTS (SELECT 1 FROM identidad.expediente_medida_cuenta m WHERE m.usuario_id = u.id
                                    AND (u.estado IN ('SUSPENDIDO', 'BLOQUEADO_SEGURIDAD')
                                         OR (u.estado IN ('ACTIVO', 'INCOMPLETO_KYC', 'PENDIENTE_VERIFICACION', 'PRE_REGISTRO')
                                             AND m.cerrada_en > now() - make_interval(secs => ?))))
                     ORDER BY u.id LIMIT ? FOR SHARE OF u
                    """,
                    desde,
                    volvieronHace.toSeconds(),
                    tanda);
            cuentas.forEach(f -> emitir(outbox, dsl, f.get(0, UUID.class), f.get(1, String.class), ctx));
            return cuentas.isEmpty()
                    ? Optional.empty()
                    : Optional.of(cuentas.getLast().get(0, UUID.class));
        });
    }

    /**
     * El estado que la cuenta acaba de tomar. Se llama con la fila de la cuenta ya tomada (el {@code UPDATE} o el {@code FOR
     * SHARE}) y la hora se lee recien ahi, del reloj de la base: asi {@code desde} respeta el orden real de los cambios.
     */
    static void emitir(Outbox outbox, DSLContext dsl, UUID usuarioId, String estado, ContextoSesion ctx) {
        OffsetDateTime desde = dsl.fetchSingle("SELECT clock_timestamp()").get(0, OffsetDateTime.class);
        var acceso = PuedeAutenticarse.accesoDelParticipante(estado);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        EVENTO,
                        "usuario",
                        usuarioId,
                        Map.of(
                                "usuarioId", usuarioId.toString(),
                                "acceso", acceso.name(),
                                "desde", desde.toInstant().toString()),
                        UUID.fromString(ctx.traza().id())));
        UUID traza = UUID.fromString(ctx.traza().id());
        // Dos sitios con el valor escrito: asi el extractor de esquemas sabe que `habilitadas` es booleano.
        if (acceso == PuedeAutenticarse.Acceso.COMPLETO) {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            SALIDAS,
                            "salidas_de_persona",
                            usuarioId,
                            Map.of(
                                    "usuarioId",
                                    usuarioId.toString(),
                                    "habilitadas",
                                    true,
                                    "decididaEn",
                                    desde.toInstant().toString()),
                            traza));
        } else {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            SALIDAS,
                            "salidas_de_persona",
                            usuarioId,
                            Map.of(
                                    "usuarioId",
                                    usuarioId.toString(),
                                    "habilitadas",
                                    false,
                                    "decididaEn",
                                    desde.toInstant().toString()),
                            traza));
        }
    }
}
