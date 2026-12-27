package bo.aportaya.erp;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU101Presupuestar;
import bo.aportaya.erp.aplicacion.CU102AltaDeTercero;
import bo.aportaya.erp.aplicacion.CU103AprobarFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta;
import bo.aportaya.erp.aplicacion.CU105DepreciarActivo;
import bo.aportaya.erp.aplicacion.CU106GenerarEstadoFinanciero;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.infraestructura.ActivosRepositorio;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
import bo.aportaya.erp.infraestructura.ComprasRepositorio;
import bo.aportaya.erp.infraestructura.ListadoDeCuentasPorCobrarRepositorio;
import bo.aportaya.erp.infraestructura.ListadosDeErpRepositorio;
import bo.aportaya.erp.infraestructura.ListadosDeTercerosRepositorio;
import bo.aportaya.erp.infraestructura.OrdenesDeCompraRepositorio;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.erp.infraestructura.PresupuestoRepositorio;
import bo.aportaya.erp.infraestructura.TercerosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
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

/** El armado del carril de erp, con las piezas construidas a mano. */
abstract class BaseDeErp {

    static DSLContext dsl;
    static DSLContext dslFixtura;
    static TransactionTemplate transaccion;
    static TransactionTemplate transaccionDelDueno;
    static FixturaDeErp fixtura;
    protected static Consumidos consumidos;

    /** Un mes se cierra despues de su ultimo dia (R-CTB-17), y los ejercicios de ensayo estan en el futuro. */
    static final Reloj DESPUES_DE_TODO = Reloj.fijo(java.time.Instant.parse("9000-01-01T12:00:00Z"));

    static CU100AbrirCerrarPeriodo periodoCU;
    static CU101Presupuestar presupuestoCU;
    static CU102AltaDeTercero terceroCU;
    static CU103FacturaDeProveedor facturaCU;
    static CU103AprobarFactura aprobacionCU;
    static CU104CobrarCuenta cobroCU;
    static CU105DepreciarActivo depreciacionCU;
    static CU106GenerarEstadoFinanciero estadoCU;
    static ConsultarListadosDeErp listadosCU;
    static bo.aportaya.erp.dominio.LibroContable libro;

    @BeforeAll
    static void armar() {
        // Con la ruta de esquemas del rol desplegado: una funcion de otro esquema, sin calificar, aca tampoco se ve.
        var fuente = (DriverManagerDataSource) ComoElServicio.conRol("svc_erp");
        fuente.setUrl(fuente.getUrl() + "%20-c%20search_path=erp,catalogo,comun");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeErp(dslFixtura);
        consumidos = new Consumidos("erp");

        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("erp");
        var periodos = new PeriodoRepositorio();
        var compras = new ComprasRepositorio();
        var terceros = new TercerosRepositorio();
        var cobranzas = new CobranzasRepositorio();
        var activos = new ActivosRepositorio();
        var presupuestos = new PresupuestoRepositorio();

        // H4.S5.M1: el libro lo da nucleo-financiero por contrato. Aca, un DOBLE declarado (LibroContableDeEnsayo) que
        // responde lo que la base de PRUEBA tiene, para que las pruebas de CU-100 y CU-106 afirmen lo mismo que antes.
        // El adaptador real: LibroContablePorHttpTest; el productor: LibroDelPeriodoRepositorioTest
        // (nucleo-financiero).
        libro = new LibroContableDeEnsayo(dslFixtura);
        periodoCU = new CU100AbrirCerrarPeriodo(
                datos, periodos, libro, outbox, DESPUES_DE_TODO, transaccion.getTransactionManager());
        presupuestoCU = new CU101Presupuestar(datos, presupuestos, outbox, Reloj.delSistema());
        terceroCU = new CU102AltaDeTercero(
                datos,
                terceros,
                new OrdenesDeCompraRepositorio(),
                new bo.aportaya.erp.infraestructura.BitacoraDeAccesos(),
                outbox,
                Reloj.delSistema());
        facturaCU = new CU103FacturaDeProveedor(
                datos,
                compras,
                terceros,
                new OrdenesDeCompraRepositorio(),
                periodos,
                presupuestos,
                outbox,
                Reloj.delSistema());
        aprobacionCU = new CU103AprobarFactura(datos, compras, periodos, outbox, Reloj.delSistema());
        cobroCU = new CU104CobrarCuenta(datos, cobranzas, outbox, Reloj.delSistema());
        depreciacionCU = new CU105DepreciarActivo(datos, activos, periodos, outbox, Reloj.delSistema());
        estadoCU = new CU106GenerarEstadoFinanciero(
                datos, presupuestos, periodos, libro, outbox, Reloj.delSistema(), transaccion.getTransactionManager());
        listadosCU = listados(Reloj.delSistema());
    }

    /** Los listados del backoffice (carril A · A6) con el reloj que la prueba necesite. */
    static ConsultarListadosDeErp listados(Reloj reloj) {
        return new ConsultarListadosDeErp(
                new Datos(dsl),
                new ListadosDeErpRepositorio(),
                new ListadosDeTercerosRepositorio(),
                new ListadoDeCuentasPorCobrarRepositorio(),
                reloj,
                true);
    }

    protected ContextoSesion contextoDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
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

    /** Devuelve el mensaje con que la BASE rechaza, o vacio si no rechazo. */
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
