package bo.aportaya.plataforma.datos;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Set;
import javax.sql.DataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionTimedOutException;
import org.springframework.transaction.support.DefaultTransactionStatus;

/**
 * Ninguna transaccion de un pedido se confirma despues de su {@link PlazoDelPedido}.
 *
 * <p>Lo cuidan los dos lados. La base corta una espera de bloqueo, una sentencia o una transaccion quieta que pase lo que queda; se
 * le dice en cada transaccion porque hay un PgBouncer entre medio. Y aca se mira el reloj justo antes del COMMIT, que es lo unico
 * que cuenta el total: PostgreSQL 16 no tiene un tope para la transaccion entera.
 */
public class GestorConPlazo extends JdbcTransactionManager {

    private static final long serialVersionUID = 1L;

    /** Serializacion, abrazo mortal y transaccion que ya habia fallado. */
    private static final Set<String> DESHECHAS = Set.of("40001", "40P01", "25P02");

    public GestorConPlazo(DataSource fuente) {
        super(fuente);
    }

    @Override
    protected void prepareTransactionalConnection(Connection conexion, TransactionDefinition definicion)
            throws SQLException {
        super.prepareTransactionalConnection(conexion, definicion);
        var restante = PlazoDelPedido.restante();
        if (restante.isEmpty()) {
            return;
        }
        String queda = exigirQueQuede(restante.get()).toMillis() + "ms";
        try (var ajuste = conexion.prepareStatement(
                """
                SELECT set_config('statement_timeout', ?, true), set_config('lock_timeout', ?, true),
                       set_config('idle_in_transaction_session_timeout', ?, true)
                """)) {
            for (int i = 1; i <= 3; i++) {
                ajuste.setString(i, queda);
            }
            ajuste.execute();
        }
    }

    /** En segundos enteros, para arriba: el corte exacto lo hacen la base y {@link #doCommit}. */
    @Override
    protected int determineTimeout(TransactionDefinition definicion) {
        int pedido = super.determineTimeout(definicion);
        return PlazoDelPedido.restante()
                .map(queda -> (int) exigirQueQuede(queda).plusMillis(999).toSeconds())
                .map(queda -> pedido == TransactionDefinition.TIMEOUT_DEFAULT ? queda : Math.min(pedido, queda))
                .orElse(pedido);
    }

    @Override
    protected void doCommit(DefaultTransactionStatus estado) {
        if (PlazoDelPedido.vencido()) {
            // Se deshace aca y no se deja para la limpieza: devolver la conexion a autocommit confirmaria lo pendiente.
            doRollback(estado);
            throw vencio();
        }
        try {
            super.doCommit(estado);
        } catch (RuntimeException fallo) {
            if (!laBaseLoRechazo(fallo)) {
                PlazoDelPedido.quedoSinSaber();
            }
            throw fallo;
        }
    }

    /**
     * Una regla que se mira al confirmar, o un choque entre transacciones: la base contesto y deshizo. Eso se sabe, y decir «no
     * sabemos» haria repetir para siempre. Lista cerrada: cualquier otro estado, o ninguno, queda en duda.
     */
    private static boolean laBaseLoRechazo(Throwable fallo) {
        for (Throwable causa = fallo; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && sql.getSQLState() != null) {
                String estado = sql.getSQLState();
                return estado.startsWith("23") || estado.startsWith("P0") || DESHECHAS.contains(estado);
            }
        }
        return false;
    }

    private static Duration exigirQueQuede(Duration queda) {
        if (queda.toMillis() < 1) {
            throw vencio();
        }
        return queda;
    }

    private static TransactionTimedOutException vencio() {
        return new TransactionTimedOutException("El pedido paso su plazo: no se confirma nada");
    }
}
