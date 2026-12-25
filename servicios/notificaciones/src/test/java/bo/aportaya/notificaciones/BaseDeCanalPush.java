package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.GestionarCanalPush;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.CanalPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Alta, renovacion y baja del token push contra PostgreSQL real y con el ROL DE PRODUCCION ({@code svc_notificaciones},
 * politicas de fila encendidas): lo que se afirma es lo que ve el emisor de push (CU-80), no lo que dice el codigo.
 * Los tokens son sinteticos.
 */
abstract class BaseDeCanalPush extends BaseDeNotificaciones {

    protected static final String T1 = "token-sintetico-uno-" + "a".repeat(40);
    protected static final String T2 = "token-sintetico-dos-" + "b".repeat(40);

    protected GestionarCanalPush servicio;
    protected TransactionTemplate tx;
    protected DSLContext comoServicio;
    protected final NotificacionRepositorio emisor = new NotificacionRepositorio();

    private static DataSource fuenteConRolDelServicio() {
        var c = BaseDePrueba.contenedor();
        return new DelegatingDataSource(new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword())) {
            @Override
            public Connection getConnection() throws SQLException {
                Connection conexion = super.getConnection();
                try (Statement s = conexion.createStatement()) {
                    s.execute("SET ROLE svc_notificaciones");
                }
                return conexion;
            }
        };
    }

    @BeforeEach
    void armarConElRolDelServicio() {
        DataSource fuente = fuenteConRolDelServicio();
        comoServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        tx = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        servicio = new GestionarCanalPush(new Datos(comoServicio), new CanalPushRepositorio(), Reloj.delSistema());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected GestionarCanalPush.CanalRegistrado alta(UUID usuario, String token, String plataforma) {
        return tx.execute(e -> servicio.registrar(token, plataforma, contextoDe(usuario)));
    }

    protected int baja(UUID usuario) {
        return tx.execute(e -> servicio.darDeBaja(contextoDe(usuario)));
    }

    /** Lo que el emisor ve hoy para esa persona: el token del canal PUSH verificado y activo. */
    protected String tokenQueVeElEmisor(UUID usuario) {
        return tx.execute(e -> comoServicio
                .fetchOptional("SELECT 1") // fuerza la conexion de la transaccion
                .flatMap(x -> new bo.aportaya.plataforma.datos.Datos(comoServicio)
                        .conContexto(contextoDe(usuario), dsl -> emisor.canalVerificado(dsl, usuario, Canal.PUSH))
                        .map(NotificacionRepositorio.CanalDestino::identificador))
                .orElse(null));
    }

    protected int filas(UUID usuario, String estado) {
        return contar(
                "SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ? AND tipo = 'PUSH' AND estado = ?",
                usuario,
                estado);
    }

    protected List<Object> enParalelo(int n, java.util.function.IntFunction<Callable<Object>> trabajo)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<Object>> futuros = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<Object> t = trabajo.apply(i);
                futuros.add(pool.submit(() -> {
                    salida.await();
                    return t.call();
                }));
            }
            salida.countDown();
            List<Object> resultados = new ArrayList<>();
            for (Future<Object> f : futuros) {
                try {
                    resultados.add(f.get());
                } catch (Exception e) {
                    resultados.add(e.getCause() == null ? e : e.getCause());
                }
            }
            return resultados;
        } finally {
            pool.shutdownNow();
        }
    }
}
