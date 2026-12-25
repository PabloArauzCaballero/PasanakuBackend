package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.AporteAplicado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.Resultado;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El recargo y su reverso llegan por dos topicos con grupos de consumo distintos: ninguno de los dos ordenes puede dejar
 * el fondo acreditado con dinero ya devuelto.
 */
class CUIngresoAlFondoDesordenTest extends BaseDeIngresoAlFondo {

    private IngresoAlFondo.TransaccionReversada reversoDe(AporteAplicado e) {
        return new IngresoAlFondo.TransaccionReversada(
                UUID.randomUUID(), UUID.randomUUID(), e.transaccionId(), UUID.randomUUID());
    }

    @Test
    @DisplayName("desorden: si el reverso llega ANTES que su recargo (dos topicos, sin orden), el fondo no se acredita")
    void reversoAntesQueElRecargo() {
        var f = fondoCon("200.00");
        var e = alFondo(f.grupoId(), "25.00", Moneda.BOB);

        assertThat(revertir(reversoDe(e))).isEqualTo(Resultado.NO_ES_DEL_FONDO);
        assertThat(anotar(e)).isEqualTo(Resultado.REVERSADO_ANTES);

        assertThat(saldoDisponible(f.fondoId())).isEqualByComparingTo("200.00");
        assertThat(recargosDelFondo(f.fondoId())).isZero();
        assertThat(ajustesDelFondo(f.fondoId())).isZero();
    }

    @Test
    @DisplayName("desorden concurrente: recargo y reverso a la vez dejan el fondo como estaba, gane quien gane")
    void recargoYReversoALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            var f = fondoCon("200.00");
            var e = alFondo(f.grupoId(), "25.00", Moneda.BOB);
            var r = reversoDe(e);
            var hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
            try {
                java.util.List<java.util.concurrent.Callable<Resultado>> tareas =
                        java.util.List.of(() -> anotar(e), () -> revertir(r));
                for (var res : hilos.invokeAll(tareas)) {
                    res.get();
                }
            } finally {
                hilos.shutdown();
            }

            assertThat(saldoDisponible(f.fondoId())).isEqualByComparingTo("200.00");
        }
    }
}
