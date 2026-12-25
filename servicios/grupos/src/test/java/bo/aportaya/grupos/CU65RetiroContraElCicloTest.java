package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.Resultado;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.TurnoEntregado;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse.Momento;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El retiro decide con lo que esta pasando en el ciclo, y no con lo que se leyo antes (hallazgos de importes en #1048). */
class CU65RetiroContraElCicloTest extends BaseDeCicloCompleto {

    @Test
    @DisplayName(
            "Dado un período abierto cuyas cuotas aportes todavía no confirmó · Cuando alguien pide su retiro · Entonces espera con AP-CU65-05, y confirmadas las cuotas se resuelve")
    void conCuotasSinConfirmar() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        entregar(grupo, turnos.get(0), UUID.randomUUID());
        abrir(turnos.get(1));
        Turno ultimo = turnos.get(2);

        assertThatThrownBy(() -> pedirRetiroSinConfirmar(ultimo, "100.00"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).contains("CU65-05"));
        // Confirmadas DESPUES de preguntarle a aportes cuanto debe: su respuesta no las incluye.
        confirmarCuotas(ultimo, OffsetDateTime.now().plusMinutes(1));
        assertThatThrownBy(() -> pedirRetiroSinConfirmar(ultimo, "100.00"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).contains("CU65-05"));

        assertThat(pedirRetiro(ultimo, "100.00").posicion().momentoDeLiquidacion())
                .isEqualTo(Momento.AL_CIERRE_DEL_CICLO);
    }

    @Test
    @DisplayName(
            "concurrencia: la entrega se confirma mientras pide el retiro; espera y se rechaza como quien ya cobró")
    void laEntregaEntraMientrasPideElRetiro() throws Exception {
        UUID grupo = iniciado();
        Turno primero = turnos(grupo).get(0);
        var tomado = new java.util.concurrent.CountDownLatch(1);
        var pedido = new java.util.concurrent.CountDownLatch(1);

        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var entrega = hilos.submit(() -> transaccion.execute(t -> {
                dsl.execute("SET LOCAL ROLE svc_grupos");
                var r = marcar.procesar(new TurnoEntregado(
                        UUID.randomUUID(), UUID.randomUUID(), grupo, primero.periodoId(), primero.id()));
                tomado.countDown();
                esperar(pedido);
                return r;
            }));
            esperar(tomado);
            var retiro = hilos.submit(() -> pedirRetiroSinConfirmar(primero, "100.00"));
            esperarQueHayaAlguienEsperando();
            pedido.countDown();

            assertThat(entrega.get(20, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(Resultado.APLICADO);
            assertThatThrownBy(() -> retiro.get(20, java.util.concurrent.TimeUnit.SECONDS))
                    .cause()
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().toString()).contains("CU65-02"));
        }
        assertThat(uno("SELECT estado FROM grupos.participante WHERE id = ?", primero.participanteId()))
                .isEqualTo("ACTIVO");
    }

    private static void esperar(java.util.concurrent.CountDownLatch senal) {
        try {
            assertThat(senal.await(20, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException cortado) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(cortado);
        }
    }

    /** Espera por condicion: hasta que el retiro quede frenado en la fila del turno que la entrega tiene tomada. */
    private void esperarQueHayaAlguienEsperando() {
        long tope = System.nanoTime() + java.time.Duration.ofSeconds(20).toNanos();
        while (contar("SELECT count(*)::int FROM pg_locks WHERE NOT granted") == 0) {
            assertThat(System.nanoTime())
                    .as("el retiro no llego a esperar la fila")
                    .isLessThan(tope);
            java.util.concurrent.locks.LockSupport.parkNanos(20_000_000L);
        }
    }
}
