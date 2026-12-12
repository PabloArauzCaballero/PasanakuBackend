package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.ReglasDeGobierno;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M14 · IDCU-FRAGIL-101 — «la plataforma no se queda sin administrador» sin carrera.
 * Dos transacciones reales: mientras una tiene tomado el candado de continuidad (la que esta
 * entre su comprobacion y su escritura), la comprobacion de la otra ESPERA; al terminar la
 * primera, sigue. Asi la segunda cuenta ya lo confirmado por la primera.
 *
 * <p>No cuenta administradores globales a proposito: la base de pruebas es compartida y esa
 * cuenta cambiaria de una clase a otra; lo que se prueba es la serializacion, que es la causa.
 */
class CU08ContinuidadConcurrenteTest extends BaseDeCU04 {

    @Test
    @DisplayName(
            "Dada una transacción que ya tomó el candado de continuidad · Cuando otra evalúa «no dejar sin administrador» · Entonces espera hasta que la primera termina")
    void laSegundaComprobacionEspera() throws Exception {
        AccesosRepositorio accesos = new AccesosRepositorio();
        CountDownLatch primeraTieneElCandado = new CountDownLatch(1);
        CountDownLatch liberarPrimera = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<?> primera = pool.submit(() -> transaccion.execute(e -> {
            accesos.serializarContinuidadDeAdministracion(dsl);
            primeraTieneElCandado.countDown();
            try {
                liberarPrimera.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return null;
        }));
        assertThat(primeraTieneElCandado.await(20, TimeUnit.SECONDS)).isTrue();

        Future<?> segunda = pool.submit(() -> transaccion.execute(e -> {
            try {
                ReglasDeGobierno.noDejaSinAdministrador(
                        accesos, dsl, List.of(), Optional.empty(), OffsetDateTime.now(ZoneOffset.UTC));
            } catch (ErrorDeNegocio ignorado) {
                // Que la regla rechace o no depende de cuantos administradores haya: aqui solo importa cuando corre.
            }
            return null;
        }));

        boolean terminoSinEsperar;
        try {
            segunda.get(1500, TimeUnit.MILLISECONDS);
            terminoSinEsperar = true;
        } catch (TimeoutException esperado) {
            terminoSinEsperar = false;
        }
        assertThat(terminoSinEsperar)
                .as("la comprobacion de la segunda no puede correr mientras la primera tiene el candado")
                .isFalse();

        liberarPrimera.countDown();
        primera.get(20, TimeUnit.SECONDS);
        segunda.get(20, TimeUnit.SECONDS); // ahora si sigue
        pool.shutdown();
    }
}
