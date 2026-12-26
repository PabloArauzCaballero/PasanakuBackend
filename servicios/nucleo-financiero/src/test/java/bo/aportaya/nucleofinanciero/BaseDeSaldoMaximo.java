package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Condicion 92 con el maximo del catalogo. Toda transaccion, tambien la que anota el rechazo, corre como el servicio. */
abstract class BaseDeSaldoMaximo extends BaseDeBilletera {

    protected static final String NIVEL = "ESTANDAR";

    protected CU10RecargarSaldo recargas;
    protected CU12TransferirSaldo transferencias;
    protected TransactionTemplate comoServicio;

    @BeforeEach
    void armarSaldoMaximo() {
        dslFixtura.execute("UPDATE nucleo_financiero.orden_recarga SET estado = 'EXPIRADA' WHERE estado = 'PENDIENTE'");
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", NIVEL, "MES", new BigDecimal("100000.00"), null);
        fixtura.limite("TRANSFERENCIA", NIVEL, "MES", new BigDecimal("100000.00"), null);
        var fuente =
                new DelegatingDataSource(
                        ((DataSourceTransactionManager) transaccion.getTransactionManager()).getDataSource()) {
                    @Override
                    public Connection getConnection() throws SQLException {
                        Connection conexion = super.getConnection();
                        try (var orden = conexion.createStatement()) {
                            orden.execute("SET ROLE svc_nucleo_financiero");
                        }
                        return conexion;
                    }
                };
        comoServicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        DSLContext suyo = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transferencias = SaldoMaximoDePrueba.transferenciaPorNivel(suyo, comoServicio, Reloj.delSistema());
        recargas = SaldoMaximoDePrueba.recargaCon(SaldoMaximoDePrueba.porNivel());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    protected static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    protected void maximo(String nivel, String monto) {
        dslFixtura.execute(
                "DELETE FROM catalogo.limite_operativo_billetera WHERE concepto = 'SALDO_MAXIMO' AND nivel_debida_diligencia = ?",
                nivel);
        fixtura.limite("SALDO_MAXIMO", nivel, "OPERACION", new BigDecimal(monto), null);
    }

    protected UUID billeteraCon(String saldo) {
        UUID cuenta = fixtura.billetera(fixtura.usuario(), NIVEL, BigDecimal.ZERO);
        if (new BigDecimal(saldo).signum() > 0) {
            fixtura.acreditar(cuenta, new BigDecimal(saldo));
        }
        return cuenta;
    }

    protected UUID cargar(UUID cuenta, String monto) {
        var ctx = contextoDe(fixtura.titular(cuenta));
        return transaccion.execute(t -> recargas.solicitar(
                        new SolicitudDeRecarga(
                                "sm-" + UUID.randomUUID(),
                                cuenta,
                                bob(monto),
                                Dinero.cero(Moneda.BOB),
                                "QR",
                                Optional.empty()),
                        ctx)
                .ordenRecargaId());
    }

    protected void transferir(UUID origen, UUID destino, String monto) {
        transferir(transferencias, "sm-" + UUID.randomUUID(), origen, destino, monto);
    }

    protected void transferir(CU12TransferirSaldo caso, String clave, UUID origen, UUID destino, String monto) {
        var ctx = contextoDe(fixtura.titular(origen));
        caso.intento(
                ctx,
                () -> caso.ejecutar(
                        new EntradaTransferencia(
                                clave, origen, destino, bob(monto), "aporte", Optional.empty(), Optional.empty()),
                        ctx));
    }

    protected ErrorDeNegocio rechazo(org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        ErrorDeNegocio e = catchThrowableOfType(ErrorDeNegocio.class, accion);
        if (e == null) {
            throw new AssertionError("se esperaba un rechazo y no lo hubo");
        }
        return e;
    }

    /** Lo que tiene segun el libro, en centavos. */
    protected BigDecimal saldo(UUID cuenta) {
        return dslFixtura
                .fetchOne(
                        "SELECT coalesce(sum(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END), 0) FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = ?",
                        cuenta)
                .get(0, BigDecimal.class);
    }

    protected int rechazosAnotados(UUID origen, UUID destino) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.rechazo_de_recepcion WHERE usuario_id = ? AND cuenta_destino_id = ?",
                fixtura.titular(origen),
                destino);
    }

    /** Los codigos de rechazo de las que no entraron. Cualquier otro error rompe la prueba. */
    protected static List<String> aLaVez(Runnable... acciones) throws Exception {
        var largada = new CyclicBarrier(acciones.length);
        try (var hilos = Executors.newFixedThreadPool(acciones.length)) {
            var tareas = new ArrayList<java.util.concurrent.Future<String>>();
            for (Runnable accion : acciones) {
                tareas.add(hilos.submit(() -> {
                    largada.await(20, TimeUnit.SECONDS);
                    try {
                        accion.run();
                        return "";
                    } catch (ErrorDeNegocio e) {
                        return e.codigo().valor();
                    }
                }));
            }
            var rechazos = new ArrayList<String>();
            for (var tarea : tareas) {
                String codigo = tarea.get(60, TimeUnit.SECONDS);
                if (!codigo.isEmpty()) {
                    rechazos.add(codigo);
                }
            }
            return rechazos;
        }
    }

    /** El rechazo de quien envia: el mismo siempre, sin decir por que. */
    protected static void esElDeSiempre(ErrorDeNegocio e) {
        assertThat(e.codigo().valor()).isEqualTo("AP-CU12-03");
        assertThat(e.getMessage())
                .isEqualTo("Esa persona no puede recibir ese importe por ahora. No se movio nada de tu saldo.");
        assertThat(e.detalle()).isEmpty();
    }
}
