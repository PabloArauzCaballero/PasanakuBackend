package bo.aportaya.kyc;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.ExecuteContext;
import org.jooq.ExecuteListener;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;

/**
 * El gestor de transacciones de las pruebas de kyc (H4.S3.M4: copia de la de identidad, sin cambios), con un <b>modo barrido</b> opcional (B-04).
 *
 * <p>Las pruebas de integracion entran a PostgreSQL como el superusuario del contenedor, que no ve las politicas de
 * fila: un camino que escribe en una tabla con RLS sin haber fijado antes el contexto de la sesion pasa en verde y en
 * produccion, con el rol real del servicio, responde 500 / SQLSTATE 42501 (el defecto de #555 y #556).
 *
 * <p>Con {@code -Daportaya.pruebas.rol=svc_kyc} cada transaccion que abre este gestor empieza con
 * {@code SET LOCAL ROLE svc_kyc}: el caso de uso corre con el rol de la aplicacion y las semillas, que van fuera de
 * transaccion, siguen como superusuario. Sin la propiedad el gestor es el de siempre. {@code SET LOCAL} muere en el
 * COMMIT o el ROLLBACK, asi que la conexion vuelve limpia al pool.
 */
final class TransaccionesDePrueba {

    /** Propiedad de sistema del modo barrido; la reenvia {@code integrationTest} desde {@code -Paportaya.pruebas.rol}. */
    static final String PROPIEDAD = "aportaya.pruebas.rol";

    private static final Pattern ROL_DE_SERVICIO = Pattern.compile("svc_[a-z_]+");

    private TransaccionesDePrueba() {}

    static DataSourceTransactionManager gestor(DataSource fuente) {
        String rol = System.getProperty(PROPIEDAD, "").strip();
        if (rol.isEmpty()) {
            return new DataSourceTransactionManager(fuente);
        }
        if (!ROL_DE_SERVICIO.matcher(rol).matches()) {
            throw new IllegalArgumentException(PROPIEDAD + " debe ser un rol de servicio (svc_...): " + rol);
        }
        return new ComoRolDeServicio(fuente, rol);
    }

    /**
     * Las semillas de las pruebas, que a veces se siembran DENTRO de la transaccion del caso de uso: en modo barrido
     * cada sentencia de este {@code DSLContext} corre como el dueno ({@code SET LOCAL ROLE NONE}) y despues se vuelve al
     * rol del servicio. Asi el barrido mide el camino de produccion y no tropieza con la semilla. Sin modo barrido
     * devuelve el mismo contexto.
     */
    static DSLContext comoDueno(DSLContext dsl) {
        String rol = System.getProperty(PROPIEDAD, "").strip();
        if (rol.isEmpty()) {
            return dsl;
        }
        if (!ROL_DE_SERVICIO.matcher(rol).matches()) {
            throw new IllegalArgumentException(PROPIEDAD + " debe ser un rol de servicio (svc_...): " + rol);
        }
        return dsl.configuration().deriveAppending(new SemillaComoDueno()).dsl();
    }

    private static final class SemillaComoDueno implements ExecuteListener {

        private static final String ROL_PREVIO = "aportaya.pruebas.rol-previo";

        @Override
        public void executeStart(ExecuteContext ctx) {
            try {
                if (ctx.connection().getAutoCommit()) {
                    return; // fuera de transaccion la semilla ya corre como el dueno
                }
                try (Statement st = ctx.connection().createStatement();
                        var r = st.executeQuery("SELECT current_user, session_user")) {
                    r.next();
                    String actual = r.getString(1);
                    if (actual.equals(r.getString(2))
                            || !ROL_DE_SERVICIO.matcher(actual).matches()) {
                        return;
                    }
                    ctx.data(ROL_PREVIO, actual);
                }
                cambiar(ctx, "SET LOCAL ROLE NONE");
            } catch (SQLException e) {
                throw new IllegalStateException("no se pudo sembrar como el dueno", e);
            }
        }

        @Override
        public void executeEnd(ExecuteContext ctx) {
            Object previo = ctx.data(ROL_PREVIO);
            if (previo != null) {
                // Validado contra la lista blanca en executeStart.
                cambiar(ctx, "SET LOCAL ROLE " + previo);
            }
        }

        private static void cambiar(ExecuteContext ctx, String sentencia) {
            try (Statement st = ctx.connection().createStatement()) {
                st.execute(sentencia);
            } catch (SQLException e) {
                throw new IllegalStateException("no se pudo cambiar el rol de la semilla", e);
            }
        }
    }

    /** Fija el rol del servicio al abrir la transaccion, despues de {@code setAutoCommit(false)}. */
    private static final class ComoRolDeServicio extends DataSourceTransactionManager {

        private final String rol;

        ComoRolDeServicio(DataSource fuente, String rol) {
            super(fuente);
            this.rol = rol;
        }

        @Override
        protected void prepareTransactionalConnection(Connection conexion, TransactionDefinition definicion)
                throws SQLException {
            super.prepareTransactionalConnection(conexion, definicion);
            try (Statement sentencia = conexion.createStatement()) {
                // El rol ya paso por la lista blanca de arriba: no es entrada de usuario.
                sentencia.execute("SET LOCAL ROLE " + rol);
            }
        }
    }
}
