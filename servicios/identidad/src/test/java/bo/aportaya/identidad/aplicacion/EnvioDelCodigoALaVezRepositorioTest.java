package bo.aportaya.identidad.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import bo.aportaya.identidad.BaseDeReplicasDeIdentidad;
import bo.aportaya.identidad.CupoLibre;
import bo.aportaya.identidad.dominio.TurnosDeCalculo;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.infraestructura.CodigosDeDesafioEnBase;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.plataforma.datos.Datos;
import java.time.Duration;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-04 §2a · el codigo del ingreso sale despues del pedido: dos a la vez, en dos replicas, dejan uno solo. */
class EnvioDelCodigoALaVezRepositorioTest extends BaseDeReplicasDeIdentidad {

    private final Queue<String> enviados = new ConcurrentLinkedQueue<>();
    private final CountDownLatch primeroEnviando = new CountDownLatch(1);
    private final CountDownLatch dosEnviando = new CountDownLatch(2);

    /** El correo tarda: mientras el primero sale, el segundo pedido ya esta en marcha. */
    private CorreoDeVerificacion correoLento() {
        var correo = mock(CorreoDeVerificacion.class);
        doAnswer(envio -> {
                    enviados.add(envio.getArgument(1));
                    dosEnviando.countDown();
                    primeroEnviando.countDown();
                    // Si el otro tambien llega hasta aca, los dos estan mandando a la vez. Si espera su turno, se
                    // sigue.
                    dosEnviando.await(3, TimeUnit.SECONDS);
                    return null;
                })
                .when(correo)
                .enviarCodigoDeAcceso(any(), any(), any());
        return correo;
    }

    private CompletableFuture<Void> enviarDesdeUnaReplica(UUID usuario) {
        var termino = new CompletableFuture<Void>();
        var factor = new DesafioLocal(
                correoLento(),
                new CodigosDeDesafioEnBase(dsl, new SecretoDeInvitacion(PEPPER)),
                new CupoLibre(),
                java.time.Instant::now);
        new EnvioDelCodigoDeIngreso(
                        new Datos(dsl),
                        factor,
                        transaccion.getTransactionManager(),
                        new TurnosDeCalculo(4, 1, 4, Duration.ofSeconds(5)),
                        tarea -> CompletableFuture.runAsync(tarea).whenComplete((nada, error) -> {
                            if (error == null) {
                                termino.complete(null);
                            } else {
                                termino.completeExceptionally(error);
                            }
                        }))
                .enviar(
                        usuario,
                        "CORREO",
                        DESTINO,
                        "10.0.0.8",
                        UUID.randomUUID().toString());
        return termino;
    }

    @Test
    @DisplayName("concurrencia: dos pedidos a la vez en dos replicas mandan un correo y dejan un codigo vivo")
    void unSoloCodigoVivo() throws Exception {
        UUID ana = persona();

        var uno = enviarDesdeUnaReplica(ana);
        assertThat(primeroEnviando.await(10, TimeUnit.SECONDS)).isTrue();
        var dos = enviarDesdeUnaReplica(ana);
        CompletableFuture.allOf(uno, dos).get(30, TimeUnit.SECONDS);

        assertThat(enviados).hasSize(1);
        assertThat(siembra.fetchOne(
                                """
                                SELECT count(*) FROM identidad.token_verificacion
                                 WHERE usuario_id = ? AND estado IN ('EMITIDO','ENVIADO')
                                """,
                                ana)
                        .get(0, Integer.class))
                .isEqualTo(1);
    }
}
