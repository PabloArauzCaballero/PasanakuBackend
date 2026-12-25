package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PuedeAutenticarse;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dice que cuentas no abren una sesion completa por una medida de CU-134 ({@code identidad.cuenta_restringida}). Le sirve a
 * {@code notificaciones}: un aviso guardado en una bandeja que la persona no puede abrir no prueba que se entero, y sin esa
 * prueba no corre ningun plazo en su contra (regla 91.4).
 *
 * <p>Sale con el cambio de estado y en su transaccion. Una vez por dia, y al arrancar, se repiten las que siguen
 * restringidas: cubre las medidas anteriores a este evento. Repetirlo no cambia nada del otro lado.
 */
@Service
public class CuentasRestringidas {

    static final String EVENTO = "identidad.cuenta_restringida";

    private final Datos datos;
    private final Outbox outbox;
    private final Reloj reloj;

    public CuentasRestringidas(Datos datos, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** @return el ultimo id de la tanda, o vacio si no queda ninguna */
    @Transactional
    public Optional<UUID> repetirTanda(UUID desde, int tanda, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            // Con la fila tomada: una revocacion simultanea espera y su aviso sale despues de este.
            List<UUID> restringidas = dsl.fetch(
                            """
                            SELECT u.id FROM identidad.usuario u
                             WHERE u.estado IN ('SUSPENDIDO', 'BLOQUEADO_SEGURIDAD') AND u.id > ?
                               AND EXISTS (SELECT 1 FROM identidad.expediente_medida_cuenta m WHERE m.usuario_id = u.id)
                             ORDER BY u.id LIMIT ? FOR SHARE OF u
                            """,
                            desde,
                            tanda)
                    .getValues(0, UUID.class);
            restringidas.forEach(id -> emitir(outbox, dsl, id, "SUSPENDIDO", ctx, ahora));
            return restringidas.isEmpty() ? Optional.empty() : Optional.of(restringidas.getLast());
        });
    }

    /** El estado que la cuenta acaba de tomar. {@code desde} ordena: gana el mas nuevo. */
    static void emitir(
            Outbox outbox, DSLContext dsl, UUID usuarioId, String estado, ContextoSesion ctx, OffsetDateTime desde) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        EVENTO,
                        "usuario",
                        usuarioId,
                        Map.of(
                                "usuarioId", usuarioId.toString(),
                                "restringida", Boolean.toString(!PuedeAutenticarse.segun(Optional.of(estado))),
                                "desde", desde.toInstant().toString()),
                        UUID.fromString(ctx.traza().id())));
    }
}
