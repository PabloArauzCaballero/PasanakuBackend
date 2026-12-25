package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.messaging.Message;

/** El outbox sale en el orden en que se escribio: dos avisos seguidos de la misma persona no se dan vuelta. */
class RelevoOrdenRepositorioTest extends BaseDePruebaMensajeria {

    private static final int TANDA = 100;
    private static final org.jooq.Table<?> EVENTOS = DSL.table(DSL.name(ESQUEMA, "evento_dominio"));

    private final Outbox outbox = new Outbox(ESQUEMA);
    private final UUID persona = UUID.randomUUID();
    private final List<String> publicados = new ArrayList<>();

    @SuppressWarnings("unchecked")
    private void relevar() {
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        when(kafka.send(any(Message.class))).thenAnswer(inv -> {
            publicados.add(String.valueOf(((Message<?>) inv.getArgument(0)).getPayload())
                    .replaceAll("\\D", ""));
            return CompletableFuture.completedFuture(mock(SendResult.class));
        });
        new Relevo(
                        ESQUEMA,
                        dsl,
                        kafka,
                        new SimpleMeterRegistry(),
                        10,
                        Duration.ofMillis(10),
                        Duration.ofMinutes(5),
                        Duration.ofSeconds(2))
                .relevar();
    }

    private void emitir(DSLContext tx, int numero) {
        outbox.emitir(
                tx,
                new EventoDominio(
                        "nucleo_financiero.evento_de_prueba",
                        "prueba",
                        persona,
                        Map.of("n", String.valueOf(numero)),
                        UUID.randomUUID()));
    }

    private static List<String> del(int desde, int hasta) {
        return IntStream.rangeClosed(desde, hasta).mapToObj(String::valueOf).toList();
    }

    @Test
    @DisplayName("una tanda entera sale por antiguedad, aunque la base guarde las filas en otro orden")
    void laTandaSaleOrdenada() {
        for (int i = 1; i <= TANDA; i++) {
            emitir(dsl, i);
        }
        // La fila 1 pasa a ser la mas nueva y la 100 la mas vieja: en la tabla quedan al reves de como tienen que
        // salir.
        dsl.execute("UPDATE {0} SET ocurrido_en = now() - make_interval(secs => (payload->>'n')::int)", EVENTOS);

        relevar();

        assertThat(publicados).containsExactlyElementsOf(del(1, TANDA).reversed());
    }

    @Test
    @DisplayName("los eventos de una misma transaccion no empatan y salen en el orden en que se emitieron")
    void unaTransaccion() {
        dsl.transaction(t -> IntStream.rangeClosed(1, 50).forEach(i -> emitir(t.dsl(), i)));

        assertThat(dsl.fetchValue("SELECT count(DISTINCT ocurrido_en)::int FROM {0}", EVENTOS))
                .isEqualTo(50);
        relevar();

        assertThat(publicados).containsExactlyElementsOf(del(1, 50));
    }

    @Test
    @DisplayName("concurrencia: la transaccion que empezo antes pero escribio despues sale despues")
    void laQueEsperoSaleDespues() {
        dsl.transaction(lenta -> {
            lenta.dsl().fetch("SELECT 1");
            // Otra conexion empieza despues, escribe primero y confirma: es la que tenia tomada la cuenta.
            dsl.transaction(rapida -> emitir(rapida.dsl(), 1));
            emitir(lenta.dsl(), 2);
        });

        relevar();

        assertThat(publicados).containsExactlyElementsOf(del(1, 2));
    }
}
