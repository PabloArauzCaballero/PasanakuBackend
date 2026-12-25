package bo.aportaya.plataforma.mensajeria;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.jooq.Record;

/** El medidor {@value #METRICA}: cuanto espera el evento mas viejo del outbox. Es la alarma de un relevo detenido. */
final class EdadDelAtraso {

    static final String METRICA = "aportaya.outbox.edad_mas_viejo_segundos";

    private final AtomicLong segundos = new AtomicLong();

    EdadDelAtraso(MeterRegistry metricas) {
        // Micrometer guarda el valor con referencia debil: si nadie mas lo sostiene, el medidor pasa a NaN y no avisa.
        Gauge.builder(METRICA, segundos, AtomicLong::get).strongReference(true).register(metricas);
    }

    void fijar(long edad) {
        segundos.set(edad);
    }

    void medir(List<Record> tomados) {
        // La edad se mide sobre lo que se ACABA de tomar, no sobre todo lo PENDIENTE: es
        // una aproximacion barata (sin otra consulta) que igual detecta un outbox atascado,
        // porque un atasco real deja tandas viejas en cada corrida.
        if (tomados.isEmpty()) {
            segundos.set(0);
            return;
        }
        OffsetDateTime masViejo = tomados.get(0).get("ocurrido_en", OffsetDateTime.class);
        segundos.set(Duration.between(masViejo.toInstant(), Instant.now()).toSeconds());
    }
}
