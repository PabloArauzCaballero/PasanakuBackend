package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.GestionarCanalPush;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.CanalPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
class CU80CanalPushTest extends BaseDeNotificaciones {

    private static final String T1 = "token-sintetico-uno-" + "a".repeat(40);
    private static final String T2 = "token-sintetico-dos-" + "b".repeat(40);

    private GestionarCanalPush servicio;
    private TransactionTemplate tx;
    private DSLContext comoServicio;
    private final NotificacionRepositorio emisor = new NotificacionRepositorio();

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

    private GestionarCanalPush.CanalRegistrado alta(UUID usuario, String token, String plataforma) {
        return tx.execute(e -> servicio.registrar(token, plataforma, contextoDe(usuario)));
    }

    private int baja(UUID usuario) {
        return tx.execute(e -> servicio.darDeBaja(contextoDe(usuario)));
    }

    /** Lo que el emisor ve hoy para esa persona: el token del canal PUSH verificado y activo. */
    private String tokenQueVeElEmisor(UUID usuario) {
        return tx.execute(e -> comoServicio
                .fetchOptional("SELECT 1") // fuerza la conexion de la transaccion
                .flatMap(x -> new bo.aportaya.plataforma.datos.Datos(comoServicio)
                        .conContexto(contextoDe(usuario), dsl -> emisor.canalVerificado(dsl, usuario, Canal.PUSH))
                        .map(NotificacionRepositorio.CanalDestino::identificador))
                .orElse(null));
    }

    private int filas(UUID usuario, String estado) {
        return contar(
                "SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ? AND tipo = 'PUSH' AND estado = ?",
                usuario,
                estado);
    }

    @Test
    @DisplayName(
            "Dado un participante autenticado con un token de dispositivo nuevo · Cuando registra su canal push · Entonces queda un canal PUSH activo y verificado suyo y el emisor lo ve")
    void alta() {
        UUID ana = fixtura.usuario();

        var registrado = alta(ana, T1, "ANDROID");

        assertThat(filas(ana, "ACTIVO")).isEqualTo(1);
        assertThat(dslFixtura.fetchValue(
                        "SELECT plataforma || '|' || verificado FROM notificaciones.canal_vinculado WHERE id = ?",
                        registrado.id()))
                .isEqualTo("ANDROID|true");
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T1);
    }

    @Test
    @DisplayName(
            "Dado un participante que ya registró su token · Cuando repite el mismo alta · Entonces es la misma fila y no se duplica nada")
    void idempotente() {
        UUID ana = fixtura.usuario();

        var primera = alta(ana, T1, "ANDROID");
        var segunda = alta(ana, T1, "ANDROID");

        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ?", ana))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un participante con un token ya registrado · Cuando FCM lo rota y registra el token nuevo · Entonces el anterior queda dado de baja y el emisor ve solo el nuevo")
    void renovacion() {
        UUID ana = fixtura.usuario();
        alta(ana, T1, "ANDROID");

        alta(ana, T2, "ANDROID");

        assertThat(filas(ana, "ACTIVO")).isEqualTo(1);
        assertThat(filas(ana, "DADO_DE_BAJA")).isEqualTo(1);
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T2);
    }

    @Test
    @DisplayName(
            "Dado un participante con canal push activo · Cuando cierra sesión y se da de baja el canal · Entonces el emisor ya no ve canal, repetir la baja no hace nada y volver a registrar reactiva la misma fila")
    void baja() {
        UUID ana = fixtura.usuario();
        var original = alta(ana, T1, "ANDROID");

        assertThat(baja(ana)).isEqualTo(1);
        assertThat(tokenQueVeElEmisor(ana)).isNull();
        assertThat(baja(ana)).isZero();

        var reactivado = alta(ana, T1, "ANDROID");
        assertThat(reactivado.id()).isEqualTo(original.id());
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T1);
    }

    @Test
    @DisplayName(
            "rechaza: la baja de Beto no toca el canal de Ana, y el canal de Ana no es visible para Beto (autorizacion por objeto)")
    void unoNoTocaAlOtro() {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        alta(ana, T1, "ANDROID");

        assertThat(baja(beto)).isZero();

        assertThat(filas(ana, "ACTIVO")).isEqualTo(1);
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T1);
        assertThat(tokenQueVeElEmisor(beto)).isNull();
    }

    @Test
    @DisplayName(
            "Dado un dispositivo cuya persona anterior no cerró sesión · Cuando otra persona registra el mismo token · Entonces el canal pasa a la persona nueva y la anterior queda sin push")
    void traspasoDeDispositivo() {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        var deAna = alta(ana, T1, "ANDROID");

        var deBeto = alta(beto, T1, "ANDROID");

        assertThat(deBeto.id()).isEqualTo(deAna.id());
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE identificador = ?", T1))
                .isEqualTo(1);
        assertThat(tokenQueVeElEmisor(beto)).isEqualTo(T1);
        assertThat(tokenQueVeElEmisor(ana)).isNull();
    }

    @Test
    @DisplayName(
            "rechaza: token corto, con caracteres raros o plataforma fuera del catalogo es AP-CU80-06 y no deja fila")
    void invalidos() {
        UUID ana = fixtura.usuario();

        for (String malo : new String[] {"corto", "a".repeat(19), "a".repeat(256), "a".repeat(30) + " /x", null}) {
            assertThatThrownBy(() -> alta(ana, malo, "ANDROID")).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                assertThat(e.codigo().valor()).isEqualTo("AP-CU80-06");
                assertThat(e.getMessage()).doesNotContain(String.valueOf(malo == null ? "\u0000" : malo));
            });
        }
        assertThatThrownBy(() -> alta(ana, T1, "WEB")).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU80-06"));
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ?", ana))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado tokens de 20 y de 255 caracteres, los extremos válidos · Cuando se registran · Entonces entran enteros y el emisor ve el último")
    void extremosValidos() {
        UUID ana = fixtura.usuario();
        String corto = "k".repeat(20);
        String largo = "x".repeat(255); // con VARCHAR(150) no habria entrado

        alta(ana, corto, "ANDROID");
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(corto);

        alta(ana, largo, "IOS");
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(largo);
    }

    @Test
    @DisplayName(
            "rechaza: si la persona pidio no recibir push (BLOQUEADO_POR_USUARIO) el alta es AP-CU80-07 y no se reactiva nada")
    void bloqueadoPorLaPersona() {
        UUID ana = fixtura.usuario();
        var original = alta(ana, T1, "ANDROID");
        dslFixtura.execute(
                "UPDATE notificaciones.canal_vinculado SET estado = 'BLOQUEADO_POR_USUARIO' WHERE id = ?",
                original.id());

        assertThatThrownBy(() -> alta(ana, T2, "ANDROID")).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU80-07"));

        assertThat(filas(ana, "ACTIVO")).isZero();
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ?", ana))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: 8 altas simultaneas del MISMO token de la misma persona dejan una sola fila y ningun error")
    void mismoTokenEnParalelo() throws Exception {
        UUID ana = fixtura.usuario();

        List<Object> resultados =
                enParalelo(8, i -> () -> alta(ana, T1, "ANDROID").id());

        assertThat(resultados).allSatisfy(r -> assertThat(r).isInstanceOf(UUID.class));
        assertThat(resultados.stream().distinct().count()).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ?", ana))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: 8 tokens distintos a la vez de la misma persona dejan EXACTAMENTE un canal activo")
    void tokensDistintosEnParalelo() throws Exception {
        UUID ana = fixtura.usuario();

        List<Object> resultados = enParalelo(
                8,
                i -> () -> alta(ana, "token-paralelo-" + i + "-" + "c".repeat(30), "ANDROID")
                        .id());

        assertThat(resultados).allSatisfy(r -> assertThat(r).isInstanceOf(UUID.class));
        assertThat(filas(ana, "ACTIVO")).isEqualTo(1);
        assertThat(tokenQueVeElEmisor(ana)).isNotNull();
    }

    @Test
    @DisplayName("concurrencia: dos personas se disputan el mismo aparato a la vez: queda UNA fila, de una de las dos")
    void dosPersonasMismoToken() throws Exception {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();

        List<Object> resultados = enParalelo(
                2, i -> () -> alta(i == 0 ? ana : beto, T1, "ANDROID").id());

        assertThat(resultados).allSatisfy(r -> assertThat(r).isInstanceOf(UUID.class));
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE identificador = ?", T1))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM notificaciones.canal_vinculado WHERE identificador = ? AND estado = 'ACTIVO'",
                        T1))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un canal push registrado · Cuando el emisor consulta el canal verificado de la persona · Entonces ve el token y, tras la baja, ninguno")
    void laConsultaDelEmisorVeElCanalRegistrado() {
        UUID ana = fixtura.usuario();
        alta(ana, T1, "ANDROID");
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T1);

        baja(ana);

        assertThat(tokenQueVeElEmisor(ana)).isNull();
    }

    private List<Object> enParalelo(int n, java.util.function.IntFunction<Callable<Object>> trabajo) throws Exception {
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
