package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * La transaccion de los organismos del lote (mismo patron que {@code CU139ComprarAAliado.enTransaccion}): una por paso,
 * con el contexto de sesion puesto para RLS. Las llamadas a otros servicios van SIEMPRE fuera (regla 98.3).
 */
@Component
public class TransaccionDeSocios {

    private final Datos datos;
    private final TransactionTemplate transaccion;

    public TransaccionDeSocios(Datos datos, PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    public <T> T en(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return transaccion.execute(t -> datos.conContexto(ctx, trabajo));
    }

    /**
     * Igual que {@link #en}, con el rol de sistema: para leer o escribir lo que la politica de fila reserva a su titular (los
     * vinculos de un negocio, las compras que recibio). {@code trabajo} TIENE que autorizar primero, con el rol de la
     * persona en ese negocio: el usuario del contexto no cambia.
     */
    public <T> T comoSistema(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return en(ctx, dsl -> Datos.comoSistema(dsl, () -> trabajo.apply(dsl)));
    }

    /** Si la falla de la base es la violacion de ESA unicidad (SQLSTATE 23505 con el nombre de la restriccion). */
    public static boolean violo(RuntimeException e, String restriccion) {
        Throwable t = e;
        while (t != null) {
            String m = t.getMessage();
            if (t instanceof java.sql.SQLException sql
                    && "23505".equals(sql.getSQLState())
                    && m != null
                    && m.contains(restriccion)) {
                return true;
            }
            t = t.getCause() == t ? null : t.getCause();
        }
        return false;
    }
}
