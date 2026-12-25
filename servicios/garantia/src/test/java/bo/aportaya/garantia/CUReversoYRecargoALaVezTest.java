package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo.AporteAplicado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.Resultado;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** El recargo y su reverso a la vez: el candado por transaccion original es lo que impide que ninguno vea al otro. */
class CUReversoYRecargoALaVezTest extends BaseDeRecargoYReverso {

    @Test
    @DisplayName("concurrencia: recargo y reverso a la vez, 150 rondas; ninguna deja el fondo con plata ya devuelta")
    @Timeout(120)
    void simultaneos() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (int ronda = 0; ronda < 150; ronda++) {
                var c = caso();
                var largada = new CyclicBarrier(2);
                var a = hilos.submit(() -> {
                    largada.await();
                    return anotar(c.recargo());
                });
                var b = hilos.submit(() -> {
                    largada.await();
                    return revertir(c.reverso());
                });
                a.get();
                b.get();
                quedaComoSiNada(c);
            }
        }
    }

    /**
     * El cruce exacto que pierde plata: el primero ya leyo y escribio pero no confirmo, y el segundo entra. Con el candado
     * el segundo ESPERA; sin el, no ve al primero y termina. El primero confirma cuando el segundo espera o termino.
     */
    private void cruzar(Caso c, Runnable primero, Runnable segundo) throws Exception {
        try (var hilos = Executors.newSingleThreadExecutor()) {
            var elSegundo = COMO_SERVICIO.execute(t -> {
                primero.run();
                var enCurso = hilos.submit(segundo);
                while (!enCurso.isDone() && !alguienEspera()) {
                    Thread.onSpinWait();
                }
                return enCurso;
            });
            elSegundo.get();
        }
        quedaComoSiNada(c);
    }

    private static boolean alguienEspera() {
        return (Boolean) dslFixtura.fetchValue(
                "SELECT EXISTS (SELECT 1 FROM pg_locks WHERE locktype = 'advisory' AND NOT granted)");
    }

    @Test
    @DisplayName("concurrencia: el reverso entra con el recargo escrito y sin confirmar; no se pierde")
    @Timeout(30)
    void elReversoEntraConElRecargoSinConfirmar() throws Exception {
        var c = caso();
        cruzar(c, () -> ingreso.anotar(c.recargo()), () -> revertir(c.reverso()));
    }

    @Test
    @DisplayName("concurrencia: el recargo entra con el reverso guardado y sin confirmar; no queda plata de mas")
    @Timeout(30)
    void elRecargoEntraConElReversoSinConfirmar() throws Exception {
        var c = caso();
        cruzar(c, () -> ingreso.revertir(c.reverso()), () -> anotar(c.recargo()));
    }

    @Test
    @DisplayName(
            "concurrencia: 25 recargos y sus 25 reversos sobre el MISMO fondo, cada evento dos veces; termina en 200")
    @Timeout(120)
    void muchosParesSobreElMismoFondo() throws Exception {
        var c = caso();
        List<Callable<Resultado>> llegadas = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            var r = new AporteAplicado(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    c.grupo(),
                    c.recargo().monto(),
                    "FONDO_GARANTIA");
            var v = reversoDe(r.transaccionId());
            llegadas.addAll(List.of(() -> anotar(r), () -> revertir(v), () -> anotar(r), () -> revertir(v)));
        }
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var f : hilos.invokeAll(llegadas)) {
                f.get();
            }
        }
        assertThat((BigDecimal) dslFixtura.fetchValue(
                        "SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo()))
                .isEqualByComparingTo("200.00");
        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT tipo, count(*)::int AS n FROM garantia.movimiento_fondo
                                 WHERE fondo_id = ? AND tipo IN ('RECARGO_MORA', 'AJUSTE_CONTABLE') GROUP BY tipo
                                """,
                                c.fondo())
                        .getValues("n", Integer.class))
                .containsExactly(25, 25);
    }
}
