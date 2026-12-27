package bo.aportaya.conversaciones.tiempo_real;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Armado de las pruebas de CU-153 contra PostgreSQL real, con las piezas construidas a mano (patron de publicidad). El codigo
 * bajo prueba corre con {@code svc_conversaciones} (ADR-093); el dueno solo siembra y mira.
 */
abstract class BaseDeTiempoReal {

    static DSLContext dsl;
    static DSLContext dslFixtura;
    static TransactionTemplate transaccion;
    static Datos datos;
    static FixturaDeConversaciones fixtura;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_conversaciones");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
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

    /**
     * Da por publicado lo que dejaron en el outbox las pruebas anteriores. La base es una sola para todo el modulo y
     * el relevo saca primero lo mas viejo, de a 100: con cientos de eventos ajenos adelante, el de esta prueba salia
     * despues de la espera segun la carga de la maquina. Los eventos propios los sigue publicando el relevo real.
     */
    static void apartarEventosAjenos() {
        dslFixtura.execute(
                """
                UPDATE conversaciones.evento_dominio SET estado = 'PUBLICADO', publicado_en = now()
                WHERE estado <> 'PUBLICADO'
                """);
    }

    static long contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).longValue();
    }
}
