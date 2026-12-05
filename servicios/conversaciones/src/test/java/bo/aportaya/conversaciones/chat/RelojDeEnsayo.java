package bo.aportaya.conversaciones.chat;

import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Reloj que la prueba mueve a mano (borrado a los 61 minutos, retencion vencida). */
final class RelojDeEnsayo implements Reloj {

    private final AtomicReference<Instant> ahora =
            new AtomicReference<>(Instant.now().truncatedTo(ChronoUnit.MICROS));

    @Override
    public Instant ahora() {
        return ahora.get();
    }

    void fijar(Instant momento) {
        ahora.set(momento.truncatedTo(ChronoUnit.MICROS));
    }

    void avanzar(Duration cuanto) {
        ahora.updateAndGet(a -> a.plus(cuanto));
    }
}
