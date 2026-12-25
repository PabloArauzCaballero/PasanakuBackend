package bo.aportaya.identidad.consumo;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios;
import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios.Alarma;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** El borde con Kafka de la condicion 173 cuando las alarmas dejan de revisarse. Sin broker: el mensaje se arma aca. */
class ConsumidorDeAlarmasSinRevisarTest {

    private static final UUID EVENTO = UUID.fromString("33333333-4444-4555-8666-777777777774");
    private final AvisarASuperusuarios avisos = mock(AvisarASuperusuarios.class);
    private final ConsumidorDeAlarmasSinRevisarKafka consumidor = new ConsumidorDeAlarmasSinRevisarKafka(avisos);

    private static ConsumerRecord<String, String> mensaje(String valor) {
        var r = new ConsumerRecord<>(ConsumidorDeAlarmasSinRevisarKafka.TEMA, 0, 0L, "ALR-44", valor);
        for (String cabecera : List.of("event_id", "correlation_id")) {
            r.headers().add(cabecera, EVENTO.toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("pide el aviso con el numero y la situacion que trae, y su event_id como clave")
    void pideElAviso() {
        consumidor.alRecibir(mensaje(
                "{\"codigo\":\"ALR-44\",\"situacion\":\"DISPARADA\",\"ultimaSenalEn\":\"2026-12-25T12:00:00Z\"}"));

        verify(avisos).avisarPorEvento(eq(EVENTO), eq(List.of(new Alarma("ALR-44", "DISPARADA", false))), any());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "no es json",
                "{\"codigo\":\"Fulano debe Bs 100\",\"situacion\":\"DISPARADA\"}",
                "{\"codigo\":\"ALR-44\",\"situacion\":\"OTRA\"}"
            })
    @DisplayName("rechaza lo que no es una alarma, sin pedir nada")
    void rechaza(String valor) {
        assertThatThrownBy(() -> consumidor.alRecibir(mensaje(valor))).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(avisos);
    }
}
