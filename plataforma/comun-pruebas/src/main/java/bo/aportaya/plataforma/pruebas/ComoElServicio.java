package bo.aportaya.plataforma.pruebas;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Las dos conexiones de una prueba de integracion (ADR-093).
 *
 * <p>{@link #conRol(String)} es la del <b>codigo bajo prueba</b>: nace con el rol real de produccion ({@code svc_*}), asi que
 * las politicas de fila y los GRANT rigen igual que desplegado. {@link #dueno()} es solo para sembrar fixturas y mirar el
 * resultado: el usuario del contenedor es superusuario y se saltea las dos cosas, y por eso una operacion que en TEST
 * fallaba con {@code 42501} estaba en verde.
 *
 * <p>El rol viaja como opcion de arranque de la conexion ({@code -c role=...}) y no como {@code SET ROLE}: asi ninguna
 * conexion nueva se escapa, y un {@code RESET ROLE} vuelve a {@code svc_*} y no al dueno.
 *
 * <pre>{@code
 * DataSource fuente = ComoElServicio.conRol("svc_aportes");
 * dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
 * transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
 * dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
 * }</pre>
 */
public final class ComoElServicio {

    private static final Pattern ROL = Pattern.compile("svc_[a-z_]+");

    private ComoElServicio() {}

    /** La conexion del codigo bajo prueba, con el rol de base de su servicio. */
    public static DataSource conRol(String rol) {
        if (!ROL.matcher(rol).matches()) {
            throw new IllegalArgumentException("Se esperaba el rol de un servicio (svc_*), no «" + rol + "»");
        }
        String url = url();
        String union = url.contains("?") ? "&" : "?";
        String opciones = "options=-c%20role=" + rol + "%20-c%20search_path=" + rutaDe(rol);
        return new DriverManagerDataSource(url + union + opciones, usuario(), clave());
    }

    /**
     * Los esquemas que ve ese rol, leidos de la base ({@code ALTER ROLE ... SET search_path}). PostgreSQL los aplica al
     * INICIAR SESION con el rol, no al tomarlo: sin esto la prueba veia todos los esquemas, y una funcion o una tabla ajena
     * sin calificar pasaba aca y fallaba desplegada (lo encontro E14).
     */
    private static String rutaDe(String rol) {
        String ruta = new JdbcTemplate(dueno())
                .query(
                        """
                        SELECT o.option_value FROM pg_roles r, pg_options_to_table(r.rolconfig) o
                         WHERE r.rolname = ? AND o.option_name = 'search_path'
                        """,
                        fila -> fila.next() ? fila.getString(1) : null,
                        rol);
        if (ruta == null) {
            throw new IllegalStateException("El rol " + rol + " no tiene search_path propio en la base de prueba");
        }
        return ruta.replace(" ", "");
    }

    /** La conexion del dueno: fixturas y verificacion, nunca el codigo bajo prueba. */
    public static DataSource dueno() {
        return new DriverManagerDataSource(url(), usuario(), clave());
    }

    /** El dueno en otra base de prueba ({@link BaseDePrueba#otraBase}), solo para comprobar lo que dejaron las semillas. */
    public static DataSource duenoDe(String url) {
        return new DriverManagerDataSource(url, usuario(), clave());
    }

    /**
     * La misma persona y la misma traza, con la sesion que identidad le abre a quien opera el backoffice y a las cuentas de
     * servicio ({@code SesionesController.ROL_DE_OPERADOR}). Es para las operaciones que piden un permiso del personal:
     * con la sesion de un participante la politica de fila les niega lo ajeno, igual que en produccion.
     */
    public static ContextoSesion operador(ContextoSesion quien) {
        return ContextoSesion.de(quien.usuarioId(), "BACKOFFICE", quien.traza());
    }

    // `APORTAYA_TEST_DB_URL`: una PostgreSQL ya armada con `sql/aplicar.sql`, para correr sin Docker.
    private static String url() {
        return externa()
                ? System.getenv("APORTAYA_TEST_DB_URL")
                : BaseDePrueba.contenedor().getJdbcUrl();
    }

    private static String usuario() {
        return externa()
                ? System.getenv().getOrDefault("APORTAYA_TEST_DB_USER", "pasanaku")
                : BaseDePrueba.contenedor().getUsername();
    }

    private static String clave() {
        return externa()
                ? System.getenv().getOrDefault("APORTAYA_TEST_DB_PASSWORD", "")
                : BaseDePrueba.contenedor().getPassword();
    }

    private static boolean externa() {
        String url = System.getenv("APORTAYA_TEST_DB_URL");
        return url != null && !url.isBlank();
    }
}
