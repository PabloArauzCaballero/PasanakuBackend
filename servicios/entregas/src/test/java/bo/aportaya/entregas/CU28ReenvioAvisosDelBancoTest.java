package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.aplicacion.DevolucionDelBanco;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Impedimento;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-28 · R-DES-11 · una devolucion sobre la orden rechazada no escribe {@code referencia_proveedor}: solo deja una
 * incidencia, y tiene que frenar el reenvio igual. El aviso del banco es el DOBLE declarado (regla 65).
 */
class CU28ReenvioAvisosDelBancoTest extends BaseDeReenvio {

    private void devuelve(UUID ordenId, String monto) {
        transaccion.execute(t -> devolucionCU.anotar(
                new DevolucionDelBanco.Entrada(
                        ordenId, "DEVOLUCION-" + monto, "CUENTA_CERRADA", Dinero.de(monto, Moneda.BOB)),
                tesoreria));
    }

    private int abiertas(Caso c) {
        return contar(
                """
                SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ? AND estado = 'ABIERTA'""",
                c.entregaId());
    }

    private void frenado(Caso c, SalidaOrden vieja) {
        assertThat(abiertas(c)).isEqualTo(1);
        assertThat(encendido().consultar(vieja.ordenId(), IP, pide).impedimento())
                .isEqualTo(Impedimento.AVISO_SIN_CONCILIAR);
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
        assertThat(asientos(c.entregaId())).isEmpty();
    }

    @Test
    @DisplayName(
            "Dada una orden rechazada con una devolución parcial o total del banco · Cuando se la quiere pedir · Entonces frena con AVISO_SIN_CONCILIAR")
    void devolucionAntesDelPedido() {
        for (String monto : new String[] {"1000.00", "6000.00"}) {
            Caso c = caso(true, true);
            SalidaOrden vieja = rechazada(c);

            devuelve(vieja.ordenId(), monto);

            frenado(c, vieja);
            assertThat(codigoDe(() -> encendido().pedir(vieja.ordenId(), constancia(vieja.ordenId()), IP, pide)))
                    .isEqualTo("AP-CU28-32");
            fixtura.limpiar();
        }
    }

    @Test
    @DisplayName(
            "Dado un pedido de reenvío · Cuando antes de aprobarlo el banco devuelve plata de la orden rechazada · Entonces no sale otra orden")
    void devolucionEntrePedidoYAprobacion() {
        for (String monto : new String[] {"1000.00", "6000.00"}) {
            Caso c = caso(true, true);
            SalidaOrden vieja = rechazada(c);
            UUID pedido = pedido(vieja.ordenId());

            devuelve(vieja.ordenId(), monto);

            assertThat(codigoDe(() -> aprobar(vieja.ordenId(), pedido, aprueba)))
                    .isEqualTo("AP-CU28-32");
            frenado(c, vieja);
            fixtura.limpiar();
        }
    }

    @Test
    @DisplayName(
            "Dada una devolución cuya incidencia ya se resolvió · Cuando se quiere pedir o aprobar · Entonces sigue frenado")
    void devolucionConIncidenciaResuelta() {
        for (String monto : new String[] {"1000.00", "6000.00"}) {
            Caso c = caso(true, true);
            SalidaOrden vieja = rechazada(c);
            UUID pedido = pedido(vieja.ordenId());
            devuelve(vieja.ordenId(), monto);

            dslFixtura.execute(
                    """
                    UPDATE entregas.incidencia_entrega
                       SET estado = 'RESUELTA', resolucion = 'Conciliada (prueba)'
                     WHERE entrega_id = ?""",
                    c.entregaId());

            assertThat(abiertas(c)).isZero();
            assertThat(encendido().consultar(vieja.ordenId(), IP, pide).impedimento())
                    .isEqualTo(Impedimento.AVISO_SIN_CONCILIAR);
            assertThat(codigoDe(() -> aprobar(vieja.ordenId(), pedido, aprueba)))
                    .isEqualTo("AP-CU28-32");
            assertThat(ordenes(c.entregaId())).isEqualTo(1);
            fixtura.limpiar();
        }
    }

    /** La devolucion escrita pero sin confirmar cuando se aprueba: las dos toman el candado de la orden. */
    @Test
    @DisplayName(
            "Dada una devolución que se está escribiendo · Cuando se aprueba a la vez · Entonces la aprobación la espera y no sale otra orden")
    void devolucionMientrasSeAprueba() throws Exception {
        for (String monto : new String[] {"1000.00", "6000.00"}) {
            Caso c = caso(true, true);
            SalidaOrden vieja = rechazada(c);
            UUID pedido = pedido(vieja.ordenId());
            var escrito = new CountDownLatch(1);
            var seguir = new CountDownLatch(1);
            ExecutorService hilos = Executors.newFixedThreadPool(2);
            try {
                Future<?> aviso = hilos.submit(() -> transaccion.execute(t -> {
                    devuelve(vieja.ordenId(), monto);
                    escrito.countDown();
                    esperar(seguir);
                    return null;
                }));
                esperar(escrito);
                Future<String> aprobacion =
                        hilos.submit(() -> codigoDe(() -> aprobar(vieja.ordenId(), pedido, aprueba)));
                esperarAQueHayaUnaBloqueada();
                seguir.countDown();

                aviso.get(30, TimeUnit.SECONDS);
                assertThat(aprobacion.get(30, TimeUnit.SECONDS)).isEqualTo("AP-CU28-32");
            } finally {
                seguir.countDown();
                hilos.shutdownNow();
            }
            frenado(c, vieja);
            fixtura.limpiar();
        }
    }
}
