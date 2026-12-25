package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.function.Function;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-24 · Los asientos que tocan las mismas dos cuentas en orden contrario, a la vez y con el rol real de la base. */
class CU24CarreraDeCuentasTest extends BaseDeCU24 {

    private static final int POR_LADO = 4;
    private static final int VUELTAS = 10;
    private static final BigDecimal UNO = new BigDecimal("1.00");

    private static DSLContext comoElServicio;
    private static TransactionTemplate enSuTransaccion;

    private String personas;
    private String grupos;

    @BeforeAll
    static void conSuRol() {
        DataSource fuente = ComoElServicio.conRol("svc_nucleo_financiero");
        comoElServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        enSuTransaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
    }

    private <T> T comoServicio(Function<DSLContext, T> que) {
        return enSuTransaccion.execute(e -> new Datos(comoElServicio).conContexto(comoSistema(), que::apply));
    }

    /** Personas a grupos es una transferencia; grupos a personas, un reembolso; el tercero reversa lo que asienta. */
    private void asentar(String debe, String haber, boolean yReversar) {
        var salida = comoServicio(tx -> registrar.ejecutar(
                tx,
                new EntradaAsiento(
                        OrigenAsiento.AJUSTE,
                        UUID.randomUUID(),
                        List.of(new Partida(debe, UNO, BigDecimal.ZERO), new Partida(haber, BigDecimal.ZERO, UNO)),
                        "carrera"),
                comoSistema()));
        if (yReversar) {
            comoServicio(tx -> registrar.reversar(tx, salida.asientoId(), "carrera", comoSistema()));
        }
    }

    @Test
    @DisplayName("concurrencia: transferencias, reembolsos y reversos a la vez sobre las mismas cuentas no se traban")
    void ordenContrario() throws Exception {
        personas = codigoCorto();
        grupos = codigoCorto();
        UUID deLasPersonas = fixtura.cuentaDeMovimiento(personas, "PASIVO", "ACREEDORA");
        UUID deLosGrupos = fixtura.cuentaDeMovimiento(grupos, "PASIVO", "ACREEDORA");

        List<Runnable> lados = List.of(
                () -> asentar(personas, grupos, false),
                () -> asentar(grupos, personas, false),
                () -> asentar(personas, grupos, true));
        var fallas = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(POR_LADO * lados.size())) {
            var largada = new CyclicBarrier(POR_LADO * lados.size());
            var corridas = lados.stream()
                    .flatMap(lado -> java.util.stream.IntStream.range(0, POR_LADO)
                            .mapToObj(i -> hilos.submit(() -> {
                                largada.await();
                                for (int v = 0; v < VUELTAS; v++) {
                                    lado.run();
                                }
                                return null;
                            })))
                    .toList();
            for (var corrida : corridas) {
                try {
                    corrida.get();
                } catch (ExecutionException e) {
                    fallas.add(raizDe(e));
                }
            }
        }

        assertThat(fallas).isEmpty();
        // Una transferencia y un reembolso se compensan, y cada reverso deshace lo suyo.
        assertThat(fixtura.saldoDe(deLasPersonas)).isEqualByComparingTo("0.00");
        assertThat(fixtura.saldoDe(deLosGrupos)).isEqualByComparingTo("0.00");
    }
}
