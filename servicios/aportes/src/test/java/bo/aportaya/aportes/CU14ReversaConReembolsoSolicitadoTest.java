package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte;
import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.Resultado;
import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.TransaccionReversada;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Los ataques A1, A2 y A4 de REV-8 (sexta pasada) como regresion: reversas repetidas a la vez y lo que queda en la bitacora. Dos
 * transacciones reales contra Postgres, intercaladas con latches y espera por condicion en {@code pg_locks}. Lo que pasa con los
 * reembolsos de ese pago esta en {@link CU19ReversaDelPagoTest}.
 */
class CU14ReversaConReembolsoSolicitadoTest extends BaseDeReversaDeAporte {

    private static final Duration TOPE = Duration.ofSeconds(30);

    @Test
    @DisplayName(
            "concurrencia · A1 reversa||reversa: dos eventos distintos de la MISMA original, la primera abierta; una"
                    + " aplica, la otra YA_REVERTIDO; el saldo baja una vez y sale un solo aporte_revertido")
    void reversaContraReversa() throws Exception {
        Caso c = pagado("500.00", 10);
        UUID original = UUID.randomUUID();
        var resultados = enParalelo(
                reversoDe(original, c.obligacion(), "500.00"), reversoDe(original, c.obligacion(), "500.00"));

        assertThat(resultados).containsExactlyInAnyOrder(Resultado.REVERTIDO, Resultado.YA_REVERTIDO);
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
        assertThat(eventos("aportes.aporte_revertido", c.obligacion())).isEqualTo(1);
        assertThat(marcasDeLaOriginal(original)).isEqualTo(1);
        assertThat(filasNoAplicadas(original)).isZero();
    }

    @Test
    @DisplayName("concurrencia · A2 el mismo mensaje Kafka dos veces EN PARALELO (mismo eventoId): uno aplica, el otro"
            + " DUPLICADO")
    void mismoMensajeDosVecesEnParalelo() throws Exception {
        Caso c = pagado("500.00", 10);
        var r = reverso(c.obligacion(), "500.00");

        assertThat(enParalelo(r, r)).containsExactly(Resultado.REVERTIDO, Resultado.DUPLICADO);
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
        assertThat(eventos("aportes.aporte_revertido", c.obligacion())).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · A4 la fila de no aplicada no lleva importes ni datos de persona; una sola por original")
    void filaSinPii() {
        Caso c = pagado("500.00", 10);
        var r = reverso(c.obligacion(), "437.00");
        assertThat(revertir(r).resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);
        assertThat(revertir(reversoDe(r.transaccionOriginalId(), c.obligacion(), "437.00"))
                        .resultado())
                .isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);
        var fila = dslFixtura.fetchOne(
                "SELECT valor_nuevo::text FROM comun.bitacora_evento WHERE entidad = ? AND entidad_id = ?",
                CU14RevertirAporte.ENTIDAD_NO_APLICADA,
                r.transaccionOriginalId());

        assertThat(filasNoAplicadas(r.transaccionOriginalId())).isEqualTo(1);
        // Los ids de la fila son UUID aleatorios: el importe se busca fuera de ellos (si no, un UUID con "437" la tumba
        // al azar); el id de la persona, en el texto crudo.
        assertThat(sinIdsAleatorios(fila.get(0, String.class))).doesNotContain("437");
        assertThat(fila.get(0, String.class)).doesNotContain(c.usuario().toString());
    }

    /** La fila tal como la escribe CU14RevertirAporte, con ids FIJOS que traen los digitos de los importes. */
    private static final String FILA_CON_IDS_QUE_TRAEN_LOS_DIGITOS =
            "{\"resultado\": \"SIN_PAGO_QUE_COINCIDA\", \"obligacionId\": \"6f1c4370-2b8e-4d0a-9c3e-7a5b40012e9f\","
                    + " \"pagoId\": null, \"eventoId\": \"a4370000-4000-4000-8400-000000000437\","
                    + " \"requiereRevision\": true}";

    @Test
    @DisplayName("causa del flaky · un UUID con los digitos del importe tumbaba el doesNotContain crudo; la asercion"
            + " nueva lo tolera y sigue fallando si el importe aparece en la fila")
    void laAsercionDistingueUnIdDeUnImporte() {
        String fila = FILA_CON_IDS_QUE_TRAEN_LOS_DIGITOS;

        // La version vieja: falla sin que haya importe en la fila (falso positivo, el rojo al azar del CI).
        assertThatThrownBy(() -> assertThat(fila).doesNotContain("437")).isInstanceOf(AssertionError.class);
        assertThatThrownBy(() -> assertThat(fila).doesNotContain("400")).isInstanceOf(AssertionError.class);

        // La nueva: sin importe, verde.
        assertThat(sinIdsAleatorios(fila)).doesNotContain("437").doesNotContain("400");

        // La nueva SI falla si el importe se filtra, en cualquier forma y campo que no sea un id.
        for (String filtrado : List.of(
                fila.replace("}", ", \"monto\": 437.00}"),
                fila.replace("}", ", \"monto\": 437}"),
                fila.replace("}", ", \"monto\": \"437.00\"}"),
                fila.replace("}", ", \"centavos\": 43700}"),
                fila.replace("true}", "\"Bs 437.00\"}"))) {
            assertThatThrownBy(() -> assertThat(sinIdsAleatorios(filtrado)).doesNotContain("437"))
                    .as(filtrado)
                    .isInstanceOf(AssertionError.class);
        }
        assertThatThrownBy(() -> assertThat(sinIdsAleatorios(fila.replace("}", ", \"monto\": 400.00}")))
                        .doesNotContain("400"))
                .isInstanceOf(AssertionError.class);
    }

    /** La primera reversa queda abierta con el candado hasta que la segunda espera en {@code pg_locks} o termina. */
    private List<Resultado> enParalelo(TransaccionReversada r1, TransaccionReversada r2) throws Exception {
        var segunda = new AtomicReference<CompletableFuture<CU14RevertirAporte.Salida>>();
        CountDownLatch aplicada = new CountDownLatch(1);
        CountDownLatch lanzada = new CountDownLatch(1);
        CompletableFuture<CU14RevertirAporte.Salida> a = CompletableFuture.supplyAsync(() -> transaccion.execute(t -> {
            var s = revertirCU(Reloj.delSistema()).procesar(r1);
            aplicada.countDown();
            esperar(lanzada);
            hastaQue(() -> segunda.get().isDone() || hayCandadoEnEspera());
            return s;
        }));
        esperar(aplicada);
        segunda.set(CompletableFuture.supplyAsync(() -> revertir(r2)));
        lanzada.countDown();
        return List.of(
                a.get(TOPE.toSeconds(), TimeUnit.SECONDS).resultado(),
                segunda.get().get(TOPE.toSeconds(), TimeUnit.SECONDS).resultado());
    }

    private int filasNoAplicadas(UUID original) {
        return contar(
                "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = ? AND entidad_id = ?",
                CU14RevertirAporte.ENTIDAD_NO_APLICADA,
                original);
    }

    private boolean hayCandadoEnEspera() {
        return contar("SELECT count(*)::int FROM pg_locks WHERE NOT granted") > 0;
    }

    private static void esperar(CountDownLatch latch) {
        try {
            if (!latch.await(TOPE.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("no llego en " + TOPE);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void hastaQue(BooleanSupplier condicion) {
        Instant limite = Instant.now().plus(TOPE);
        while (!condicion.getAsBoolean()) {
            if (Instant.now().isAfter(limite)) {
                throw new IllegalStateException("condicion no cumplida en " + TOPE);
            }
            LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
        }
    }
}
