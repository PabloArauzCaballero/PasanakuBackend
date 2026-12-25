package bo.aportaya.publicidad;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lo mismo que {@link BaseDePublicidad} con el codigo bajo prueba conectado como {@code svc_publicidad} ({@link
 * ComoElServicio}). La usa todo lo de la tienda (CU-138 a CU-142, CU-167 y CU-169). La entrega de anuncios (CU-113/114)
 * sigue con el dueno: con el rol real tambien la frena la politica de fila, y corregirla es de otra tanda (E3, hallazgo F8).
 */
abstract class BaseDeLaTienda extends BaseDePublicidad {

    @BeforeAll
    static void conElRolDelServicio() {
        DataSource fuente = ComoElServicio.conRol("svc_publicidad");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
    }

    static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                java.util.UUID.randomUUID(),
                new bo.aportaya.plataforma.dominio.Traza(
                        java.util.UUID.randomUUID().toString()));
    }
}
