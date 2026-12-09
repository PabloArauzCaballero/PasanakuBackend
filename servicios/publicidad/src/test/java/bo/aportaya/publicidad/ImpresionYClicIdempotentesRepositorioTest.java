package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-113 · F1.L5.M29 · un reintento con la misma clave no cobra dos veces (regla 91.1.4, R-PUB-15 y R-PUB-16). */
class ImpresionYClicIdempotentesRepositorioTest extends EscenarioDeCampana {

    @Test
    @DisplayName(
            "idempotencia · F1.L5.M29 · Dado el mismo reintento con la misma clave · Cuando se entrega y se cliquea dos veces · Entonces una sola impresion y un solo clic, y se cobra una vez")
    void laMismaClaveNoCobraDosVeces() {
        var enAire = campanaEnAire("500.00", "50.00", "20.00", "CPC");
        var claveDeImpresion = UUID.randomUUID().toString();
        var claveDeClic = UUID.randomUUID().toString();

        var una = transaccion.execute(
                t -> entregaCU.entregar(new Entrada(espacioId, null, claveDeImpresion), operaciones));
        var otra = transaccion.execute(
                t -> entregaCU.entregar(new Entrada(espacioId, null, claveDeImpresion), operaciones));
        var primerClic = transaccion.execute(t -> entregaCU.registrarClic(una.impresionId(), claveDeClic, operaciones));
        var segundoClic =
                transaccion.execute(t -> entregaCU.registrarClic(una.impresionId(), claveDeClic, operaciones));

        assertThat(otra.impresionId()).isEqualTo(una.impresionId());
        assertThat(segundoClic.clicId()).isEqualTo(primerClic.clicId());
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.impresion_anuncio WHERE anuncio_id = ?",
                        enAire.anuncioId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.clic_anuncio WHERE impresion_id = ?", una.impresionId()))
                .isEqualTo(1);
        // Un clic de 20,00 y una impresion de 0: el consumido es exactamente un cobro.
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE id = ? AND presupuesto_consumido = ?",
                        enAire.campanaId(),
                        primerClic.costo().add(una.costo())))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "idempotencia · F1.L5.M29 · Dado el mismo clic con la misma clave a la vez · Cuando dos transacciones compiten · Entonces gana una y la otra devuelve el mismo clic sin cobrar")
    void laMismaClaveBajoCarreraCobraUnaVez() throws Exception {
        var enAire = campanaEnAire("500.00", "50.00", "20.00", "CPC");
        var impresion = transaccion.execute(t -> entregaCU.entregar(new Entrada(espacioId, null), operaciones));
        var clave = UUID.randomUUID().toString();
        var barrera = new CountDownLatch(1);
        var clics = java.util.Collections.synchronizedSet(new java.util.HashSet<UUID>());
        var errores = new AtomicInteger();

        try (var piscina = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2; i++) {
                piscina.submit(() -> {
                    try {
                        barrera.await();
                        clics.add(transaccion
                                .execute(t -> entregaCU.registrarClic(impresion.impresionId(), clave, operaciones))
                                .clicId());
                    } catch (RuntimeException | InterruptedException fallo) {
                        errores.incrementAndGet();
                    }
                });
            }
            barrera.countDown();
            piscina.shutdown();
            assertThat(piscina.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(errores.get()).isZero();
        assertThat(clics).hasSize(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.clic_anuncio WHERE impresion_id = ?",
                        impresion.impresionId()))
                .isEqualTo(1);
    }
}
