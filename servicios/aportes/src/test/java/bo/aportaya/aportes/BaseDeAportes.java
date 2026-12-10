package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.DevolucionDeUnPago;
import bo.aportaya.aportes.dominio.ProveedorDeSecretoWebhook;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.DisputaPagoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.aportes.infraestructura.WebhookRepositorio;
import bo.aportaya.aportes.infraestructura.pasarela.simulada.InterpreteDeWebhookJson;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado del carril de aportes, con las piezas construidas a mano. */
abstract class BaseDeAportes {

    protected static final int UMBRAL_DE_SALUD = 70;

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static FixturaDeAportes fixtura;
    protected static Consumidos consumidos;

    protected static CU21CobrarAporte cobroCU;
    protected static bo.aportaya.aportes.aplicacion.AcreditacionDeOrdenDeCobro acreditacionDeOrden;
    protected static CU19ReembolsarPago reembolsoCU;
    protected static CU99EnrutarProveedor proveedorCU;
    protected static CU100RecibirWebhookPasarela webhookCU;

    /** El mismo secreto que firma el doble de la pasarela en los tests (Q-02). */
    protected static final String SECRETO_DE_PRUEBA = "secreto-webhook-de-prueba-para-tests";

    /**
     * La base de la corrida: la del contenedor compartido o, si esta {@code APORTAYA_TEST_DB_URL}, una
     * PostgreSQL ya armada con {@code sql/aplicar.sql} (el mismo gancho que {@code BaseDeCU04} de identidad,
     * para correr sin Docker).
     */
    private static DataSource fuente() {
        String urlExterna = System.getenv("APORTAYA_TEST_DB_URL");
        if (urlExterna != null && !urlExterna.isBlank()) {
            return new DriverManagerDataSource(
                    urlExterna,
                    System.getenv().getOrDefault("APORTAYA_TEST_DB_USER", "pasanaku"),
                    System.getenv().getOrDefault("APORTAYA_TEST_DB_PASSWORD", ""));
        }
        var contenedor = BaseDePrueba.contenedor();
        return new DriverManagerDataSource(contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
    }

    @BeforeAll
    static void armar() {
        DataSource fuente = fuente();
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeAportes(dslFixtura);
        consumidos = new Consumidos("aportes");

        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("aportes");
        var obligaciones = new ObligacionRepositorio();
        var pagos = new PagoRepositorio();

        cobroCU = new CU21CobrarAporte(
                datos, obligaciones, pagos, outbox, BaseDeCalendario.mora(Reloj.delSistema()), Reloj.delSistema());
        acreditacionDeOrden = new bo.aportaya.aportes.aplicacion.AcreditacionDeOrdenDeCobro(
                new bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio(),
                obligaciones,
                cobroCU,
                outbox,
                (participante, grupo, moneda) -> Optional.empty());
        reembolsoCU = new CU19ReembolsarPago(
                datos,
                pagos,
                new DisputaPagoRepositorio(),
                obligaciones,
                consumidos,
                outbox,
                new AuditoriaRepositorio(),
                new DevolucionDeUnPago(obligaciones, BaseDeCalendario.mora(Reloj.delSistema())),
                Reloj.delSistema(),
                Duration.ofDays(7));
        proveedorCU = new CU99EnrutarProveedor(
                datos, new ProveedorPagoRepositorio(), outbox, Reloj.delSistema(), UMBRAL_DE_SALUD);

        ProveedorDeSecretoWebhook secretoFijo = codigo -> Optional.of(SECRETO_DE_PRUEBA);
        webhookCU = new CU100RecibirWebhookPasarela(
                datos,
                new ProveedorPagoRepositorio(),
                new WebhookRepositorio(),
                pagos,
                secretoFijo,
                Reloj.delSistema(),
                new InterpreteDeWebhookJson(new ObjectMapper()),
                acreditacionDeOrden);
    }

    protected ContextoSesion contextoDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    protected int contar(String consulta, Object... parametros) {
        return ((Number) dsl.fetchOne(consulta, parametros).get(0)).intValue();
    }

    protected String raizDe(Throwable e) {
        Throwable raiz = e;
        while (raiz.getCause() != null && raiz.getCause() != raiz) {
            raiz = raiz.getCause();
        }
        return String.valueOf(raiz.getMessage());
    }

    protected String rechazaLaBase(String sql) {
        try {
            transaccion.execute(estado -> {
                dsl.execute(sql);
                estado.setRollbackOnly();
                return null;
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }
}
