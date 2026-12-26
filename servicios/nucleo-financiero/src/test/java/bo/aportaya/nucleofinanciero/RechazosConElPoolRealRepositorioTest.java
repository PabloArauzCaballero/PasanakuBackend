package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Un rechazo se anota con la misma conexion que lo decidio: un pico de rechazos no se queda esperando conexiones. */
class RechazosConElPoolRealRepositorioTest extends BaseDeSaldoMaximo {

    /** El del servicio: {@code spring.datasource.hikari.maximum-pool-size}. */
    private static final String REAL = "20";

    /** A lo sumo tantas conexiones a la vez, con el rol del servicio; quien no consigue una en diez segundos, falla. */
    private static DataSource hasta(int conexiones) {
        var libres = new Semaphore(conexiones);
        return new DelegatingDataSource(ComoElServicio.conRol("svc_nucleo_financiero")) {
            @Override
            public Connection getConnection() throws SQLException {
                try {
                    if (!libres.tryAcquire(10, TimeUnit.SECONDS)) {
                        throw new SQLTransientConnectionException("sin conexiones libres");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new SQLException(e);
                }
                return queDevuelve(super.getConnection(), libres);
            }
        };
    }

    private static Connection queDevuelve(Connection real, Semaphore libres) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[] {Connection.class}, (yo, metodo, argumentos) -> {
                    if ("close".equals(metodo.getName())) {
                        libres.release();
                    }
                    try {
                        return metodo.invoke(real, argumentos);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    private static CU12TransferirSaldo con(DataSource fuente, Reloj reloj) {
        return SaldoMaximoDePrueba.transferenciaPorNivel(
                DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES),
                new TransactionTemplate(new DataSourceTransactionManager(fuente)),
                reloj);
    }

    @ParameterizedTest(name = "{0} conexiones, {1} personas a la vez")
    @CsvSource({"1, 4", REAL + ", 60"})
    @DisplayName("muchas personas rechazadas a la vez: todas reciben su rechazo y todos quedan anotados")
    void pico(int conexiones, int personas) throws Exception {
        maximo(NIVEL, "600.00");
        var recibe = IntStream.range(0, personas)
                .mapToObj(i -> billeteraCon("600.00"))
                .toList();
        var envia = IntStream.range(0, personas)
                .mapToObj(i -> billeteraCon("80.00"))
                .toList();
        var caso = con(hasta(conexiones), Reloj.delSistema());
        var intentos = IntStream.range(0, personas)
                .mapToObj(i -> (Runnable)
                        () -> transferir(caso, "pico-" + UUID.randomUUID(), envia.get(i), recibe.get(i), "10.00"))
                .toArray(Runnable[]::new);
        assertThat(aLaVez(intentos)).hasSize(personas).containsOnly("AP-CU12-03");
        for (int i = 0; i < personas; i++) {
            assertThat(rechazosAnotados(envia.get(i), recibe.get(i))).isEqualTo(1);
            assertThat(saldo(envia.get(i))).isEqualByComparingTo("80.00");
        }
    }

    @Test
    @DisplayName("dentro de otra transaccion no se intenta: el rechazo se perderia con ella")
    void noSeAnida() {
        UUID envia = billeteraCon("80.00");
        UUID recibe = billeteraCon("0.00");
        assertThatThrownBy(() -> comoServicio.executeWithoutResult(t -> transferir(envia, recibe, "10.00")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("el maximo que empieza maniana rige desde la medianoche de Bolivia, no desde la de Greenwich")
    void diaDeBolivia() {
        maximo(NIVEL, "600.00");
        dslFixtura.execute(
                "UPDATE catalogo.limite_operativo_billetera SET vigente_desde = DATE '2027-03-10' WHERE concepto = 'SALDO_MAXIMO' AND nivel_debida_diligencia = ?",
                NIVEL);
        UUID envia = billeteraCon("80.00");
        UUID recibe = billeteraCon("0.00");
        // 23:59 del 9 en Bolivia es el 10 en Greenwich.
        var antes = con(hasta(1), Reloj.fijo(Instant.parse("2027-03-10T03:59:00Z")));
        esElDeSiempre(rechazo(() -> transferir(antes, "dia-1", envia, recibe, "10.00")));
        var despues = con(hasta(1), Reloj.fijo(Instant.parse("2027-03-10T04:00:00Z")));
        transferir(despues, "dia-2", envia, recibe, "10.00");
        assertThat(saldo(recibe)).isEqualByComparingTo("10.00");
    }
}
