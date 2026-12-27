package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte;
import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.Resultado;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.SalidaSolicitud;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R8-23 (REV-8, quinta pasada) · carrera reembolso CU-19 ↔ reversa CU-14 sobre el MISMO pago, con dos transacciones reales
 * contra Postgres (dos conexiones, dos hilos). La primera queda abierta a mitad hasta que la segunda termina o queda
 * esperando un candado (se espera por condicion en {@code pg_locks}, nunca por tiempo fijo). Invariante: nunca queda un
 * reembolso vivo sobre un pago {@code REVERSADO}; gana uno solo.
 */
class CU19CarreraConReversaTest extends BaseDeReversaDeAporte {

    private static final Duration TOPE = Duration.ofSeconds(30);

    @Test
    @DisplayName(
            "concurrencia · la solicitud CU-19 abierta entra primero: la reversa espera el candado, cierra ese pedido y"
                    + " se aplica")
    void solicitudPrimero() throws Exception {
        UUID usuario = fixtura.usuario();
        var ob = fixtura.obligacion(usuario, "500.00", 10);
        var ctxU = contextoDe(usuario);
        pagar(ob.id(), ctxU, "250.00");
        UUID pago = pagar(ob.id(), ctxU, "250.00").pagoId();
        var soporte = contextoDe(fixtura.usuario());
        CountDownLatch solicitado = new CountDownLatch(1);
        var reversa = new AtomicReference<CompletableFuture<CU14RevertirAporte.Salida>>();
        CountDownLatch reversaLanzada = new CountDownLatch(1);

        CompletableFuture<SalidaSolicitud> a = CompletableFuture.supplyAsync(() -> transaccion.execute(t -> {
            var s = reembolsoCU.solicitar(
                    new EntradaReembolso(pago, bob("100.00"), "DUPLICADO", "r823-" + UUID.randomUUID()), soporte);
            solicitado.countDown();
            esperar(reversaLanzada);
            // Sin commitear: espero a que la reversa termine o quede bloqueada por el candado de la obligacion.
            hastaQue(() -> reversa.get().isDone() || hayCandadoEnEspera());
            return s;
        }));

        esperar(solicitado);
        reversa.set(CompletableFuture.supplyAsync(() -> revertir(reverso(ob.id(), "250.00"))));
        reversaLanzada.countDown();
        SalidaSolicitud solicitud = a.get(TOPE.toSeconds(), TimeUnit.SECONDS);
        var r = reversa.get().get(TOPE.toSeconds(), TimeUnit.SECONDS);

        assertThat(solicitud.estado()).isEqualTo("SOLICITADO");
        assertThat(r.resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(estadoDelPago(pago)).isEqualTo("REVERSADO");
        assertThat(estadoDe(ob.id())).isEqualTo("PAGADO_PARCIAL");
        assertThat(pagadoDe(ob.id())).isEqualByComparingTo("250.00");
        assertThat(reembolsosVivosSobreReversados(ob.id())).isZero();
    }

    @Test
    @DisplayName("concurrencia · la reversa CU-14 abierta gana: la solicitud espera el candado, ve el pago REVERSADO y"
            + " se rechaza con AP-CU19-01 sin escribir el reembolso")
    void reversaPrimero() throws Exception {
        UUID usuario = fixtura.usuario();
        var ob = fixtura.obligacion(usuario, "500.00", 10);
        var ctxU = contextoDe(usuario);
        pagar(ob.id(), ctxU, "250.00");
        UUID pago = pagar(ob.id(), ctxU, "250.00").pagoId();
        var soporte = contextoDe(fixtura.usuario());
        CountDownLatch reversado = new CountDownLatch(1);
        CountDownLatch solicitudLanzada = new CountDownLatch(1);
        var solicitud = new AtomicReference<CompletableFuture<SalidaSolicitud>>();

        CompletableFuture<CU14RevertirAporte.Salida> b = CompletableFuture.supplyAsync(() -> transaccion.execute(t -> {
            var s = revertirCU(Reloj.delSistema()).procesar(reverso(ob.id(), "250.00"));
            reversado.countDown();
            esperar(solicitudLanzada);
            hastaQue(() -> solicitud.get().isDone() || hayCandadoEnEspera());
            return s;
        }));

        esperar(reversado);
        solicitud.set(CompletableFuture.supplyAsync(() -> transaccion.execute(t -> reembolsoCU.solicitar(
                new EntradaReembolso(pago, bob("100.00"), "DUPLICADO", "r823-" + UUID.randomUUID()), soporte))));
        solicitudLanzada.countDown();
        var r = b.get(TOPE.toSeconds(), TimeUnit.SECONDS);

        assertThat(r.resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(r.pagoId()).contains(pago);
        assertThatThrownBy(() -> solicitud.get().get(TOPE.toSeconds(), TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("REVERSADO");
        assertThat(contar("SELECT count(*)::int FROM aportes.reembolso WHERE pago_id = ?", pago))
                .isZero();
        assertThat(estadoDelPago(pago)).isEqualTo("REVERSADO");
        assertThat(estadoDe(ob.id())).isEqualTo("PAGADO_PARCIAL");
        assertThat(pagadoDe(ob.id())).isEqualByComparingTo("250.00");
    }

    @Test
    @DisplayName("rechaza · aprobar vuelve a mirar el pago bajo el candado: un reembolso SOLICITADO sobre un pago"
            + " REVERSADO (el estado que dejaba la carrera antes del arreglo) no se ejecuta ni toca la cuota")
    void aprobarSobrePagoReversado() {
        Caso c = pagado("500.00", 10);
        var solicitud = transaccion.execute(t -> reembolsoCU.solicitar(
                new EntradaReembolso(c.pago(), bob("100.00"), "DUPLICADO", "r823-" + UUID.randomUUID()),
                contextoDe(fixtura.usuario())));
        // Doble de datos: la fila de historial que la reversa CU-14 escribia en la carrera de HEAD (R8-23, evidencia
        // de REV-8). Hoy solicitar ya no lo permite; aprobar tiene que defenderse igual de lo que haya en la base.
        dslFixtura.execute(
                """
                INSERT INTO aportes.historial_estado_pago (id, pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'ACREDITADO', 'REVERSADO', 'R8-23 doble de datos', clock_timestamp())
                """,
                c.pago());
        assertThat(estadoDelPago(c.pago())).isEqualTo("REVERSADO");

        assertThatThrownBy(() -> transaccion.execute(
                        t -> aprobacionCU.aprobar(solicitud.reembolsoId(), contextoDe(fixtura.usuario()))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("REVERSADO");

        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.historial_estado_reembolso WHERE reembolso_id = ?",
                        solicitud.reembolsoId()))
                .isZero();
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(eventos("aportes.reembolso_ejecutado", solicitud.reembolsoId()))
                .isZero();
    }

    private int reembolsosVivosSobreReversados(UUID obligacion) {
        return contar(
                """
                SELECT count(*)::int FROM aportes.reembolso r JOIN aportes.pago p ON p.id = r.pago_id
                 WHERE p.obligacion_id = ?
                   AND EXISTS (SELECT 1 FROM aportes.historial_estado_pago h
                                WHERE h.pago_id = p.id AND h.estado_nuevo = 'REVERSADO')
                   AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_reembolso h
                                    WHERE h.reembolso_id = r.id AND h.estado_nuevo = 'RECHAZADO')
                """,
                obligacion);
    }

    private boolean hayCandadoEnEspera() {
        return contar("SELECT count(*)::int FROM pg_locks WHERE NOT granted") > 0;
    }

    private static void esperar(CountDownLatch latch) {
        try {
            if (!latch.await(TOPE.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("la otra transaccion no llego a su punto en " + TOPE);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** Espera por condicion con tope; no es una espera por tiempo fijo. */
    private static void hastaQue(BooleanSupplier condicion) {
        Instant limite = Instant.now().plus(TOPE);
        while (!condicion.getAsBoolean()) {
            if (Instant.now().isAfter(limite)) {
                throw new IllegalStateException("la condicion no se cumplio en " + TOPE);
            }
            LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
        }
    }
}
