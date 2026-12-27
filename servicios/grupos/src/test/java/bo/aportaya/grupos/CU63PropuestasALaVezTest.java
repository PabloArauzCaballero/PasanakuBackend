package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-63 (R-GRP-09) · una votacion abierta por tipo y objeto, tambien con dos propuestas a la vez. PostgreSQL y rol reales. */
class CU63PropuestasALaVezTest extends BaseDeCU63 {

    private static final BigDecimal QUORUM = new BigDecimal("0.660");

    private String intento(UUID grupo, Optional<UUID> afectado) {
        try {
            proponer(grupo, "ADMISION_REEMPLAZO", QUORUM, afectado);
            return "PROPUESTA";
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    private int abiertas(UUID grupo) {
        return dslFixtura
                .fetchOne("SELECT count(*)::int FROM grupos.acuerdo WHERE grupo_id = ? AND estado = 'ABIERTO'", grupo)
                .get(0, Integer.class);
    }

    /** Hasta que la otra propuesta termine o quede esperando a la base. */
    private static void esperarQueLlegue(Future<String> otra) throws InterruptedException {
        Instant tope = Instant.now().plus(Duration.ofSeconds(20));
        while (!otra.isDone() && Instant.now().isBefore(tope)) {
            boolean espera = dslFixtura
                    .fetchOne(
                            "SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND query ILIKE '%insert into%acuerdo%')")
                    .get(0, Boolean.class);
            if (espera) {
                return;
            }
            TimeUnit.MILLISECONDS.sleep(20);
        }
    }

    @Test
    @DisplayName(
            "Dadas dos propuestas sobre la misma persona a la vez · Cuando ninguna ve a la otra · Entonces queda una votación y la otra recibe AP-CU63-02")
    void dosALaVez() throws Exception {
        UUID grupo = fixtura.grupoConformado(3);
        Optional<UUID> afectado =
                Optional.of(fixtura.participantesConCupo(grupo, 3).get(0));
        var hilo = Executors.newSingleThreadExecutor();
        try {
            // La primera ya escribio y todavia no confirmo: la segunda no puede leerla.
            Future<String> segunda = transaccion.execute(t -> {
                assertThat(intento(grupo, afectado)).isEqualTo("PROPUESTA");
                var otra = hilo.submit(() -> intento(grupo, afectado));
                try {
                    esperarQueLlegue(otra);
                } catch (InterruptedException cortada) {
                    throw new IllegalStateException(cortada);
                }
                return otra;
            });

            assertThat(segunda.get(30, TimeUnit.SECONDS)).isEqualTo("AP-CU63-02");
            assertThat(abiertas(grupo)).isEqualTo(1);
        } finally {
            hilo.shutdownNow();
        }
    }

    @Test
    @DisplayName(
            "Dada una votación abierta sobre una persona · Cuando se propone otra · Entonces se puede sobre otra persona, y sobre la misma recién cuando la anterior termina")
    void lasQueNoChocan() {
        UUID grupo = fixtura.grupoConformado(3);
        var participantes = fixtura.participantesConCupo(grupo, 3);
        UUID primera = proponer(grupo, "ADMISION_REEMPLAZO", QUORUM, Optional.of(participantes.get(0)));

        assertThat(intento(grupo, Optional.of(participantes.get(1)))).isEqualTo("PROPUESTA");
        assertThat(intento(grupo, Optional.of(participantes.get(0)))).isEqualTo("AP-CU63-02");

        transaccion.execute(t -> acordar.cancelar(primera, contexto()));
        assertThat(intento(grupo, Optional.of(participantes.get(0)))).isEqualTo("PROPUESTA");
        assertThat(abiertas(grupo)).isEqualTo(2);
    }
}
