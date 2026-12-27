package bo.aportaya.identidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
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
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Las conexiones de las pruebas de identidad, con el <b>rol real</b> del servicio (ADR-093).
 *
 * <p>El codigo bajo prueba usa siempre {@code ComoElServicio.conRol("svc_identidad")}: la conexion nace con ese rol, dentro y
 * fuera de una transaccion, y ningun camino corre como el dueno de la base, que no ve las politicas de fila ni los GRANT. Lo que
 * escribe la prueba va por {@link #siembra}. Dentro de una transaccion las dos usan la misma conexion, porque varias pruebas
 * siembran en la que despues se deshace.
 */
public final class TransaccionesDePrueba {

    private static final Pattern ROL_DE_SERVICIO = Pattern.compile("svc_[a-z_]+");

    private TransaccionesDePrueba() {}

    /**
     * Las sentencias de la PRUEBA (sembrar, mirar el resultado): fuera de una transaccion van por la conexion del dueno, y
     * dentro, por la de la transaccion y con su rol. Nunca se le da al codigo bajo prueba.
     */
    public static DSLContext siembra(DataSource delServicio) {
        return DSL.using(new DuenoFueraDeTransaccion(delServicio), SQLDialect.POSTGRES);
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
                    return; // fuera de transaccion no hay rol que cambiar: siembra() ya va por la conexion del dueno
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

    /** Elige la conexion en cada sentencia: la de la transaccion abierta, si hay una; si no, la del dueno. */
    private static final class DuenoFueraDeTransaccion extends DelegatingDataSource {

        private final DataSource delServicio;
        private final DataSource enTransaccion;

        DuenoFueraDeTransaccion(DataSource delServicio) {
            super(ComoElServicio.dueno());
            this.delServicio = delServicio;
            this.enTransaccion = new TransactionAwareDataSourceProxy(delServicio);
        }

        @Override
        public Connection getConnection() throws SQLException {
            return TransactionSynchronizationManager.hasResource(delServicio)
                    ? enTransaccion.getConnection()
                    : super.getConnection();
        }
    }
}
