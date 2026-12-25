package bo.aportaya.identidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.ExecuteContext;
import org.jooq.ExecuteListener;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;

/**
 * Las transacciones de las pruebas de identidad, con el <b>rol real</b> del servicio (ADR-093).
 *
 * <p>El usuario del contenedor es superusuario y no ve las politicas de fila ni los GRANT: un camino que en TEST responde
 * 42501 pasaba en verde. Cada transaccion que abre {@link #conRol} empieza con {@code SET LOCAL ROLE svc_identidad}: el
 * caso de uso corre como en produccion ({@code Datos} no acepta trabajar fuera de una transaccion, asi que no hay camino que
 * lo esquive) y las fixturas, que van fuera de transaccion, siguen como el dueno. {@code SET LOCAL} muere en el COMMIT o el
 * ROLLBACK. Es la misma conexion para los dos, y no dos conexiones, porque varias pruebas siembran dentro de la transaccion
 * que despues se deshace.
 */
public final class TransaccionesDePrueba {

    private static final Pattern ROL_DE_SERVICIO = Pattern.compile("svc_[a-z_]+");

    private TransaccionesDePrueba() {}

    public static DataSourceTransactionManager conRol(String rol, DataSource fuente) {
        if (!ROL_DE_SERVICIO.matcher(rol).matches()) {
            throw new IllegalArgumentException("Se esperaba el rol de un servicio (svc_*), no «" + rol + "»");
        }
        return new ComoRolDeServicio(fuente, rol);
    }

    /**
     * Fixturas y verificacion DENTRO de la transaccion del caso de uso: cada sentencia de este {@code DSLContext} corre como
     * el dueno ({@code SET LOCAL ROLE NONE}) y despues se vuelve al rol del servicio. Nunca se le da al codigo bajo prueba.
     */
    public static DSLContext comoDueno(DSLContext dsl) {
        return dsl.configuration().deriveAppending(new SemillaComoDueno()).dsl();
    }

    /** Un repositorio llamado suelto, con la sesion de quien opera el backoffice: la que en produccion le abre su caso de uso. */
    static <T> T comoOperador(DSLContext dsl, UUID operador, Function<DSLContext, T> trabajo) {
        var sesion = ContextoSesion.de(
                operador, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        return new Datos(dsl).conContexto(sesion, trabajo);
    }

    private static final class SemillaComoDueno implements ExecuteListener {

        private static final String ROL_PREVIO = "rol-previo";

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
