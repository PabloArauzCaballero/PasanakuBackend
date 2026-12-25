package bo.aportaya.organizador;

import bo.aportaya.organizador.aplicacion.CU93SancionarOrganizador;
import bo.aportaya.organizador.aplicacion.CU95DefinirAutomatizacion;
import bo.aportaya.organizador.aplicacion.CU96EjecutarTarea;
import bo.aportaya.organizador.infraestructura.AutomatizacionRepositorio;
import bo.aportaya.organizador.infraestructura.DesempenoRepositorio;
import bo.aportaya.organizador.infraestructura.OrganizadorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado del carril de organizador, con las piezas construidas a mano. */
abstract class BaseDeOrganizador {

    protected static final int INTENTOS_MAXIMOS_DE_TAREA = 3;
    protected static final Duration PLAZO_PARA_APELAR = Duration.ofDays(10);

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static FixturaDeOrganizador fixtura;
    protected static Consumidos consumidos;
    protected static CU93SancionarOrganizador sancionCU;
    protected static CU95DefinirAutomatizacion reglaCU;
    protected static CU96EjecutarTarea tareaCU;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_organizador");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeOrganizador(dslFixtura);
        consumidos = new Consumidos("organizador");

        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("organizador");
        var organizadores = new OrganizadorRepositorio();
        var desempenos = new DesempenoRepositorio();
        var automatizaciones = new AutomatizacionRepositorio();

        sancionCU = new CU93SancionarOrganizador(
                datos, desempenos, organizadores, outbox, Reloj.delSistema(), PLAZO_PARA_APELAR);
        reglaCU = new CU95DefinirAutomatizacion(datos, automatizaciones, outbox, Reloj.delSistema());
        tareaCU = new CU96EjecutarTarea(datos, automatizaciones, outbox, Reloj.delSistema(), INTENTOS_MAXIMOS_DE_TAREA);
    }

    protected ContextoSesion contextoDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Quien pone en marcha lo que otra persona dejo listo (R-ORG-09). */
    protected ContextoSesion otraPersona() {
        return contextoDe(fixtura.usuario());
    }

    protected int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
    }

    protected String raizDe(Throwable e) {
        Throwable raiz = e;
        while (raiz.getCause() != null && raiz.getCause() != raiz) {
            raiz = raiz.getCause();
        }
        return String.valueOf(raiz.getMessage());
    }

    protected String rechazaLaBase(String sql, Object... parametros) {
        try {
            transaccionDelDueno.execute(estado -> {
                dslFixtura.execute(sql, parametros);
                estado.setRollbackOnly();
                return null;
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }
}
