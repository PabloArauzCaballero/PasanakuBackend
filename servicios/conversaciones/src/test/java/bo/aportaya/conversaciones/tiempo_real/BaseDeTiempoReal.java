package bo.aportaya.conversaciones.tiempo_real;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Armado de las pruebas de CU-153 contra PostgreSQL real, con las piezas construidas a mano (patron de publicidad). */
abstract class BaseDeTiempoReal {

    static DSLContext dsl;
    static DSLContext dslFixtura;
    static TransactionTemplate transaccion;
    static Datos datos;
    static FixturaDeConversaciones fixtura;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        datos = new Datos(dsl);
        fixtura = new FixturaDeConversaciones(dslFixtura);
    }

    static ContextoSesion contextoDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    static <T> T enTransaccion(Supplier<T> trabajo) {
        return transaccion.execute(estado -> trabajo.get());
    }

    static long contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).longValue();
    }
}
