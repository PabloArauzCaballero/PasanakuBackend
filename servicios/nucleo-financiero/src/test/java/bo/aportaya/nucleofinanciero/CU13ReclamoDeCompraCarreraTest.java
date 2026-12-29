package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import java.sql.Connection;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-13 / CU-139 · el reclamo contra el vencimiento, el codigo del cliente y otra decision (R-BIL-40): la plata va a uno solo. */
class CU13ReclamoDeCompraCarreraTest extends BaseDeReclamoDeCompra {

    private static final int RONDAS = 10;

    /** Dos a la vez; devuelve las respuestas en orden. */
    private List<Http> juntos(Callable<Http> una, Callable<Http> otra) throws Exception {
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var r = hilos.invokeAll(List.of(una, otra));
            return List.of(r.get(0).get(), r.get(1).get());
        }
    }

    @Test
    @DisplayName("concurrencia · congelar justo cuando vence: o queda congelada, o venció y no hay reclamo")
    void congelarYVencer() throws Exception {
        for (int i = 0; i < RONDAS; i++) {
            nuevaCompra();
            UUID de = retencion;
            UUID con = reclamo;
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.retencion_saldo SET expira_en = clock_timestamp() + interval '15 milliseconds' WHERE id = ?",
                    de);
            var r = juntos(() -> congelar(de, con), () -> {
                Thread.sleep(15);
                vencer();
                return new Http(200, "{}");
            });
            boolean congelada = r.get(0).estado() == 200;
            vencer();
            assertThat(estado(de)).as("ronda " + i).isEqualTo(congelada ? "VIGENTE" : "LIBERADA");
            if (!congelada) {
                assertThat(r.get(0).codigo()).isEqualTo("AP-CU13-03");
            }
        }
    }

    @Test
    @DisplayName("concurrencia · el cliente muestra el código a la vez que soporte le devuelve la plata: va a uno solo")
    void codigoYDevolucion() throws Exception {
        for (int i = 0; i < RONDAS; i++) {
            nuevaCompra();
            UUID de = retencion;
            UUID con = reclamo;
            congelar(de, con);
            var r = juntos(() -> entregarConCodigo(de), () -> resolver(de, con, "CLIENTE"));
            unoSolo(de, r.get(0), r.get(1));
        }
    }

    @Test
    @DisplayName("concurrencia · dos decisiones contrarias a la vez: gana una y la otra recibe AP-CU13-03")
    void decisionesContrarias() throws Exception {
        for (int i = 0; i < RONDAS; i++) {
            nuevaCompra();
            UUID de = retencion;
            UUID con = reclamo;
            congelar(de, con);
            var r = juntos(() -> resolver(de, con, "NEGOCIO"), () -> resolver(de, con, "CLIENTE"));
            unoSolo(de, r.get(0), r.get(1));
        }
    }

    /** El orden que hacia abrazarse a las dos: el pago ya hace fila por la cuenta cuando llega la devolucion. */
    @Test
    @DisplayName(
            "concurrencia · el pago espera la cuenta y llega la devolución: no se abrazan, una gana y la otra recibe AP-CU13-03")
    void devolverMientrasElPagoEsperaLaCuenta() throws Exception {
        UUID de = retencion;
        UUID con = reclamo;
        congelar(de, con);
        try (Connection ocupa = BaseDePrueba.conexion();
                var hilos = Executors.newFixedThreadPool(2)) {
            ocupa.setAutoCommit(false);
            try (var s = ocupa.prepareStatement(
                    "SELECT 1 FROM nucleo_financiero.cuenta_billetera WHERE id = ? FOR UPDATE")) {
                s.setObject(1, billetera);
                s.execute();
            }
            var pago = hilos.submit(() -> resolver(de, con, "NEGOCIO"));
            esperanUnCandado(1);
            var devolucion = hilos.submit(() -> resolver(de, con, "CLIENTE"));
            esperanUnCandado(2);
            ocupa.rollback();
            unoSolo(de, pago.get(30, TimeUnit.SECONDS), devolucion.get(30, TimeUnit.SECONDS));
        }
    }

    private void esperanUnCandado(int cuantas) {
        Espera.hasta(
                Duration.ofSeconds(10),
                Duration.ofMillis(20),
                cuantas + " esperando un candado",
                () -> contar(
                                "SELECT count(*)::int FROM pg_stat_activity WHERE datname = current_database() AND cardinality(pg_blocking_pids(pid)) > 0")
                        == cuantas);
    }

    private void unoSolo(UUID de, Http alNegocio, Http alCliente) {
        String detalle = alNegocio.crudo() + alCliente.crudo();
        boolean cobro = alNegocio.estado() == 200;
        assertThat(alCliente.estado() == 200).as(detalle).isEqualTo(!cobro);
        assertThat((cobro ? alCliente : alNegocio).codigo()).as(detalle).isEqualTo("AP-CU13-03");
        assertThat(pagos(de)).isEqualTo(cobro ? 1 : 0);
        assertThat(estado(de)).isEqualTo(cobro ? "EJECUTADA" : "LIBERADA");
        assertThat(liberaciones(de)).hasSize(cobro ? 0 : 1);
    }

    @Test
    @DisplayName("concurrencia · la misma decisión repetida a la vez se ejecuta una sola vez y las dos responden igual")
    void mismaDecisionALaVez() throws Exception {
        for (String decision : List.of("NEGOCIO", "CLIENTE")) {
            nuevaCompra();
            UUID de = retencion;
            UUID con = reclamo;
            congelar(de, con);
            var r = juntos(() -> resolver(de, con, decision), () -> resolver(de, con, decision));
            assertThat(r.get(0).estado()).as(r.get(0).crudo()).isEqualTo(200);
            assertThat(r.get(1).json()).isEqualTo(r.get(0).json());
            assertThat(pagos(de) + liberaciones(de).size()).isEqualTo(1);
        }
    }
}
