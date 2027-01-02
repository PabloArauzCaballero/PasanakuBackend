package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.ResultadoDeRevocacion;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Dos transacciones reales quitan el mismo acceso a la vez: la segunda lo lee vivo y espera a la primera. */
class CU08RevocacionConcurrenteTest extends BaseDeGobiernoCU08 {

    @Test
    @DisplayName(
            "Dados dos pedidos a la vez sobre la misma asignación · Cuando el segundo escribe después · Entonces responde que ya estaba revocada y no hay otro evento")
    void laSegundaSeEntera() throws Exception {
        UUID administrador = operador();
        UUID destinatario = operador();
        UUID asignacion = transaccion
                .execute(e -> asignar(administrador, destinatario, rol("GU_B_SOPORTE_LEER")))
                .asignacionId();
        CountDownLatch primeraEscribio = new CountDownLatch(1);
        CountDownLatch liberarPrimera = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<ResultadoDeRevocacion> primera = pool.submit(() -> transaccion.execute(e -> {
            ResultadoDeRevocacion r = revocar(asignacion, administrador);
            primeraEscribio.countDown();
            try {
                liberarPrimera.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return r;
        }));
        assertThat(primeraEscribio.await(20, TimeUnit.SECONDS)).isTrue();
        Future<ResultadoDeRevocacion> segunda =
                pool.submit(() -> transaccion.execute(e -> revocar(asignacion, administrador)));
        assertThatThrownBy(() -> segunda.get(1500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
        liberarPrimera.countDown();

        assertThat(primera.get(20, TimeUnit.SECONDS).yaEstaba()).isFalse();
        assertThat(segunda.get(20, TimeUnit.SECONDS).yaEstaba()).isTrue();
        assertThat(eventos("identidad.rol_revocado", asignacion)).isEqualTo(1);
        pool.shutdown();
    }

    private static ResultadoDeRevocacion revocar(UUID asignacion, UUID administrador) {
        return gobierno.revocar(asignacion, "Cambio de funcion aprobado", EVIDENCIA, como(administrador));
    }
}
