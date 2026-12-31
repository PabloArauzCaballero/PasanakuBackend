package bo.aportaya.notificaciones;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import bo.aportaya.notificaciones.aplicacion.AvisoDelFondoDelGrupo;
import bo.aportaya.notificaciones.consumo.ConsumidorDeAvisosDelFondoKafka;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-056 · los oyentes del fondo pasan el evento, el grupo y la correlacion al aviso. Datos sinteticos. */
class ConsumidorDeAvisosDelFondoKafkaTest {

    private final UUID evento = UUID.randomUUID();
    private final UUID grupo = UUID.randomUUID();
    private final UUID correlacion = UUID.randomUUID();

    private ConsumerRecord<String, String> registro() {
        var r = new ConsumerRecord<>("t", 0, 0L, "k", "{\"grupoId\":\"" + grupo + "\"}");
        r.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", correlacion.toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName("cobertura sin saldo y fondo en alerta llegan al aviso del grupo")
    void losDosOyentes() {
        var aviso = mock(AvisoDelFondoDelGrupo.class);
        var consumidor = new ConsumidorDeAvisosDelFondoKafka(aviso);

        consumidor.sinSaldo(registro());
        verify(aviso).avisar(evento, grupo, correlacion);

        var otro = mock(AvisoDelFondoDelGrupo.class);
        new ConsumidorDeAvisosDelFondoKafka(otro).enAlerta(registro());
        verify(otro).avisar(evento, grupo, correlacion);
    }
}
