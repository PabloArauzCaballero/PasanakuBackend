package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega.Resolucion;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-162 · soporte resuelve y la entrega se confirma con el codigo: {@code publicidad} solo avisa el cierre cuando la
 * plata siguio al codigo, asi que el ticket tiene que terminar diciendo eso.
 */
class CU162CarreraConElCodigoTest extends BaseDeReclamoDeEntrega {

    @Test
    @DisplayName(
            "Dado un reclamo ya resuelto por soporte · Cuando llega que la entrega se confirmo con el codigo · Entonces el reclamo y el ticket quedan cerrados sin resolucion")
    void cierreDespuesDeResolver() {
        UUID t = tomado();
        decide(t, Resolucion.CLIENTE);

        cierra();
        cierra();

        terminoComoEntrega();
        assertThat(contar(
                        """
                        SELECT count(*) FROM conversaciones.evento_ticket WHERE ticket_atencion_id = ?
                         AND datos ->> 'motivo' = 'ENTREGADA_CON_CODIGO'""",
                        t))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una propuesta esperando confirmacion · Cuando se confirma y llega el cierre por codigo a la vez · Entonces el reclamo y el ticket terminan cerrados sin resolucion")
    void aLaVez() throws Exception {
        UUID t = tomado();
        resolver.proponer(t, Resolucion.CLIENTE, DECISION, como(operador));
        var salida = new CyclicBarrier(2);
        var confirma = CompletableFuture.runAsync(() -> {
            encontrarse(salida);
            confirmar(t, Resolucion.CLIENTE, jefatura);
        });
        var cierre = CompletableFuture.runAsync(() -> {
            encontrarse(salida);
            cierra();
        });
        cierre.get(30, TimeUnit.SECONDS);
        // Si el cierre entro primero, quien confirma recibe el rechazo; en los dos casos el final es el mismo.
        confirma.handle((v, e) -> e).get(30, TimeUnit.SECONDS);

        terminoComoEntrega();
    }

    private void terminoComoEntrega() {
        var v = delCliente();
        assertThat(v.estado()).isEqualTo("CERRADO");
        assertThat(v.reclamo().estado()).isEqualTo("CERRADO");
        assertThat(v.reclamo().resolucion()).isNull();
    }

    private static void encontrarse(CyclicBarrier encuentro) {
        try {
            encuentro.await(20, TimeUnit.SECONDS);
        } catch (Exception sinPareja) {
            throw new IllegalStateException(sinPareja);
        }
    }
}
