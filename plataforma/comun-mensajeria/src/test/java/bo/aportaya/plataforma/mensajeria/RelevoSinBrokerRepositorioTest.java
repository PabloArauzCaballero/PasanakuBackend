package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.common.KafkaException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.Message;

/** N1 · sin broker el outbox se queda quieto: ni filas tomadas ni intentos gastados. */
class RelevoSinBrokerRepositorioTest extends BaseDePruebaMensajeria {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);

    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();

    private Relevo relevo(BrokerDisponible broker) {
        return new Relevo(
                        ESQUEMA,
                        dsl,
                        kafka,
                        metricas,
                        3,
                        Duration.ofSeconds(1),
                        Duration.ofMinutes(5),
                        Duration.ofSeconds(1))
                .conBroker(broker);
    }

    private static BrokerDisponible broker(boolean antes, boolean despues) {
        return new BrokerDisponible() {
            @Override
            public boolean disponible() {
                return antes;
            }

            @Override
            public boolean comprobar() {
                return despues;
            }
        };
    }

    @Test
    @DisplayName("sin broker no toma la fila ni toca Kafka, y la edad del atraso sigue visible")
    void sinBrokerNoToma() {
        UUID id = insertarPendiente();
        dsl.update(DSL.table(DSL.name(ESQUEMA, "evento_dominio")))
                .set(
                        DSL.field("ocurrido_en", OffsetDateTime.class),
                        OffsetDateTime.now().minusMinutes(10))
                .where(DSL.field("id").eq(id))
                .execute();
        relevo(broker(false, false)).relevar();
        verifyNoInteractions(kafka);
        assertThat(filaDe(id).get("estado", String.class)).isEqualTo("PENDIENTE");
        System.gc(); // el Relevo de arriba ya no lo sostiene nadie: el medidor no puede depender de eso
        assertThat(metricas.get("aportaya.outbox.edad_mas_viejo_segundos")
                        .gauge()
                        .value())
                .isBetween(600.0, 660.0); // la edad de ese evento, no un cero
    }

    @Test
    @DisplayName("el broker cae a mitad de la tanda: todo vuelve a PENDIENTE con cero intentos")
    void cayoAMitad() {
        UUID uno = insertarPendiente();
        UUID dos = insertarPendiente();
        when(kafka.send(any(Message.class))).thenThrow(new KafkaException("sin productor"));
        relevo(broker(true, false)).relevar();
        verify(kafka).send(any(Message.class));
        for (UUID id : new UUID[] {uno, dos}) {
            assertThat(filaDe(id).get("estado", String.class)).isEqualTo("PENDIENTE");
            assertThat(filaDe(id).get("intentos", Integer.class)).isZero();
        }
    }

    @Test
    @DisplayName("con el broker arriba, un envio que revienta si cuenta un intento")
    void falloDelMensaje() {
        UUID id = insertarPendiente();
        when(kafka.send(any(Message.class))).thenThrow(new KafkaException("mensaje demasiado grande"));
        relevo(broker(true, true)).relevar();
        assertThat(filaDe(id).get("estado", String.class)).isEqualTo("PENDIENTE");
        assertThat(filaDe(id).get("intentos", Integer.class)).isEqualTo(1);
    }
}
