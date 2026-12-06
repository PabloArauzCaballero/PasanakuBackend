package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * La unica transaccion de cada caso de uso del chat (invariante 2): fija el contexto de la sesion (quien actuo queda en
 * {@code app.usuario_id}) y corre el trabajo con el rol de sistema.
 *
 * <p>Por que de sistema (L1-A8): las tablas del modulo con {@code usuario_id} (participante, preferencia, reaccion,
 * oculto, miembro) tienen la politica de fila «denegar por omision» y las demas no tienen titular. La autorizacion por
 * objeto la hace SIEMPRE el caso de uso antes de leer o escribir ({@link AccesoPorBase}): el rol de sistema no
 * reemplaza esa decision, la ejecuta. La prueba {@code rls} lo demuestra con {@code SET ROLE svc_conversaciones}.
 */
@Component
public class TransaccionDelChat {

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;

    public TransaccionDelChat(Datos datos, PlatformTransactionManager transacciones, Reloj reloj) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.reloj = reloj;
    }

    public <T> T ejecutar(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return transaccion.execute(
                t -> datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> trabajo.apply(dsl))));
    }

    public OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }

    /** La correlacion del evento: la traza de la peticion (es un UUID canonico). */
    public static UUID correlacion(ContextoSesion ctx) {
        try {
            return UUID.fromString(ctx.traza().id());
        } catch (IllegalArgumentException e) {
            return UUID.nameUUIDFromBytes(ctx.traza().id().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
