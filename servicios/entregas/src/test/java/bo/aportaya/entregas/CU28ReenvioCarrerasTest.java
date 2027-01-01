package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Impedimento;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-28 · R-DES-11 · dos a la vez, y el aviso tardio del banco sobre la orden rechazada, antes y despues de reenviar. */
class CU28ReenvioCarrerasTest extends BaseDeReenvio {

    @Test
    @DisplayName(
            "Dado un pedido de reenvío · Cuando dos personas lo aprueban a la vez, o la misma dos veces a la vez · Entonces sale una sola orden nueva")
    void dosALaVez() throws Exception {
        for (boolean misma : new boolean[] {false, true}) {
            Caso c = caso(true, true);
            SalidaOrden vieja = rechazada(c);
            UUID pedido = pedido(vieja.ordenId());
            ContextoSesion otra = misma ? aprueba : deOperador();

            List<Object> resultados =
                    aLaVez(List.of(aprueba, otra), quien -> encendido().aprobar(vieja.ordenId(), pedido, FIRMA, quien));

            assertThat(ordenes(c.entregaId())).isEqualTo(2);
            assertThat(resultados).filteredOn(r -> r instanceof ErrorDeNegocio).hasSize(misma ? 0 : 1);
            fixtura.limpiar();
        }
    }

    @Test
    @DisplayName(
            "Dado que el banco informa tarde el pago de la orden rechazada · Cuando todavía no se reenvió · Entonces frena con PAGO_INFORMADO y no sale ninguna orden ni asiento")
    void tardiaAntesDeReenviar() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID pedido = pedido(vieja.ordenId());

        pago(vieja.ordenId(), "PAGO-TARDIO-1");

        assertThat(encendido().consultar(vieja.ordenId(), pide).impedimento()).isEqualTo(Impedimento.PAGO_INFORMADO);
        assertThat(codigoDe(() -> encendido().aprobar(vieja.ordenId(), pedido, FIRMA, aprueba)))
                .isEqualTo("AP-CU28-32");
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
        assertThat(asientos(c.entregaId())).isEmpty();
        assertThat(incidencias(c, "ENTREGA_DUPLICADA", "ABIERTA")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un reenvío ya aprobado · Cuando el banco informa tarde el pago de la orden vieja · Entonces queda una incidencia CRITICA y se acredita una sola vez")
    void tardiaDespuesDeReenviar() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        var nueva = encendido().aprobar(vieja.ordenId(), pedido(vieja.ordenId()), FIRMA, aprueba);

        pago(vieja.ordenId(), "PAGO-TARDIO-2");
        pago(nueva.ordenId(), "PAGO-NUEVO-2");
        pago(nueva.ordenId(), "PAGO-NUEVO-2");

        assertThat(estadoDe(vieja.ordenId())).isEqualTo("RECHAZADA");
        assertThat(acreditados(vieja.ordenId())).isZero();
        assertThat(acreditados(nueva.ordenId())).isEqualTo(1);
        assertThat(asientos(c.entregaId())).hasSize(2);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.incidencia_entrega
                         WHERE entrega_id = ? AND tipo = 'ENTREGA_DUPLICADA' AND severidad = 'CRITICA'""",
                        c.entregaId()))
                .isEqualTo(1);
    }

    /** El aviso del banco todavia sin confirmar en la base cuando se aprueba: la aprobacion lo espera y frena. */
    @Test
    @DisplayName(
            "Dado un aviso de pago tardío que se está escribiendo · Cuando se aprueba a la vez · Entonces la aprobación lo espera y no sale otra orden")
    void tardiaMientrasSeAprueba() throws Exception {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID pedido = pedido(vieja.ordenId());
        var escrito = new CountDownLatch(1);
        var seguir = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            Future<?> aviso = hilos.submit(() -> transaccion.execute(t -> {
                pago(vieja.ordenId(), "PAGO-TARDIO-3");
                escrito.countDown();
                esperar(seguir);
                return null;
            }));
            esperar(escrito);
            Future<String> aprobacion =
                    hilos.submit(() -> codigoDe(() -> encendido().aprobar(vieja.ordenId(), pedido, FIRMA, aprueba)));
            esperarAQueHayaUnaBloqueada();
            seguir.countDown();

            aviso.get(30, TimeUnit.SECONDS);
            assertThat(aprobacion.get(30, TimeUnit.SECONDS)).isEqualTo("AP-CU28-32");
        } finally {
            seguir.countDown();
            hilos.shutdownNow();
        }
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
    }

    private interface Acto {
        Object hacer(ContextoSesion quien);
    }

    private static List<Object> aLaVez(List<ContextoSesion> quienes, Acto acto) throws Exception {
        var salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(quienes.size());
        try {
            List<Future<Object>> futuros = new ArrayList<>();
            for (ContextoSesion quien : quienes) {
                futuros.add(hilos.submit(() -> {
                    esperar(salida);
                    try {
                        return acto.hacer(quien);
                    } catch (ErrorDeNegocio rechazado) {
                        return rechazado;
                    }
                }));
            }
            salida.countDown();
            List<Object> resultados = new ArrayList<>();
            for (var futuro : futuros) {
                resultados.add(futuro.get(30, TimeUnit.SECONDS));
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
        }
    }

    private static void esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** Se espera por condicion: la base dice que hay una conexion esperando un candado. */
    private void esperarAQueHayaUnaBloqueada() {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        String bloqueadas =
                """
                SELECT count(*)::int FROM pg_stat_activity
                 WHERE wait_event_type = 'Lock' AND datname = current_database()""";
        while (contar(bloqueadas) == 0) {
            assertThat(System.nanoTime()).isLessThan(limite);
            Thread.onSpinWait();
        }
    }
}
