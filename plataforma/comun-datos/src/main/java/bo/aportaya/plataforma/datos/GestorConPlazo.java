package bo.aportaya.plataforma.datos;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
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
        } catch (RuntimeException sinRespuesta) {
            PlazoDelPedido.quedoSinSaber();
            throw sinRespuesta;
        }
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
