package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.CanalPushRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Alta, renovacion y baja del token de avisos del dispositivo de la persona autenticada (CU-80 ampliado).
 *
 * <p>La persona sale SIEMPRE del contexto de la sesion, nunca del cuerpo: un token no se puede registrar ni borrar a
 * nombre de otra persona. El alta es idempotente (la misma llamada deja una sola fila) y atomica (bloqueo asesor por
 * token y por persona, mas la unicidad {@code (tipo, identificador)} de la base como ultima defensa). El token no se
 * registra en ningun log ni viaja en ningun mensaje de error.
 */
@Service
public class GestionarCanalPush {

    private static final Pattern TOKEN = Pattern.compile("^[A-Za-z0-9:_.\\-]{20,255}$");
    private static final Set<String> PLATAFORMAS = Set.of("ANDROID", "IOS");

    /** Lo que se contesta: nunca el token. */
    public record CanalRegistrado(UUID id, String plataforma) {}

    private final Datos datos;
    private final CanalPushRepositorio canales;
    private final Reloj reloj;

    public GestionarCanalPush(Datos datos, CanalPushRepositorio canales, Reloj reloj) {
        this.datos = datos;
        this.canales = canales;
        this.reloj = reloj;
    }

    @Transactional
    public CanalRegistrado registrar(String token, String plataforma, ContextoSesion ctx) {
        // AP-CU80-06: se valida en el servidor aunque el cliente ya lo haga (regla 96.2).
        if (token == null
                || !TOKEN.matcher(token).matches()
                || plataforma == null
                || !PLATAFORMAS.contains(plataforma)) {
            throw new ErrorDeNegocio(CodigoError.de(80, 6), "El token o la plataforma del dispositivo no son validos.");
        }
        OffsetDateTime ahora = reloj.ahora().atZone(Reloj.ZONA).toOffsetDateTime();
        UUID usuarioId = ctx.usuarioId();
        return datos.conContexto(ctx, dsl -> {
            canales.bloquear(dsl, usuarioId, token);
            canales.traspasar(dsl, usuarioId, token, ahora);
            // AP-CU80-07: pedir no recibir push es una decision de la persona y sobrevive al cambio de token.
            if (canales.bloqueadoPorLaPersona(dsl, usuarioId)) {
                throw new ErrorDeNegocio(CodigoError.de(80, 7), "Pediste no recibir avisos en este dispositivo.");
            }
            canales.darDeBajaLosDemas(dsl, usuarioId, token);
            var existente = canales.delToken(dsl, usuarioId, token);
            UUID id;
            if (existente.isPresent()) {
                id = existente.get().id();
                canales.reactivar(dsl, id, plataforma, ahora);
            } else {
                id = canales.crear(dsl, usuarioId, token, plataforma, ahora);
            }
            return new CanalRegistrado(id, plataforma);
        });
    }

    /** Cierre de sesion. Idempotente: sin canal vivo no hace nada. Devuelve cuantos canales quedaron dados de baja. */
    @Transactional
    public int darDeBaja(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            dsl.execute(
                    "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "canal-push-usuario:" + ctx.usuarioId());
            return canales.darDeBajaTodos(dsl, ctx.usuarioId());
        });
    }
}
