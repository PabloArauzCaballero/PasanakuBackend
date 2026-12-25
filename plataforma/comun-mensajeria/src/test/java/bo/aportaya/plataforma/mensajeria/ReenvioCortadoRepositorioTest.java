package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.spy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.Mockito;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.Message;

/** Una corrida que se corta sigue donde quedo, y una larga sale entera y en orden. */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ReenvioCortadoRepositorioTest extends BaseDeReenvio {

    @Test
    @DisplayName("cortada a la mitad: no saltea el que fallo, y volver a pedir lo mismo sigue desde ahi")
    void cortadaALaMitad() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            ids.add(publicado(TIPO, i));
        }
        var envios = new AtomicInteger();
        KafkaTemplate<String, String> seCorta = spy(kafka);
        Mockito.doAnswer(inv -> {
                    if (envios.incrementAndGet() == 4) {
                        throw new IllegalStateException("se corto (prueba)");
                    }
                    return inv.callRealMethod();
                })
                .when(seCorta)
                .send(any(Message.class));

        var primera = reenvio(seCorta).publicar(pedido, 6, "operador.uno", MOTIVO);
        assertThat(primera.terminada()).isFalse();
        assertThat(primera.publicados()).isEqualTo(3);
        assertThat(reenviados(TIPO, ids)).containsExactlyElementsOf(ids.subList(0, 3));

        assertThat(reenvio(kafka).contar(pedido).faltaDesdeElCorte()).isEqualTo(Optional.of(3));
        var segunda = reenvio(kafka).publicar(pedido, 6, "operador.dos", MOTIVO);
        assertThat(segunda.terminada()).isTrue();
        assertThat(segunda.publicados()).isEqualTo(3);
        assertThat(reenviados(TIPO, ids)).containsExactlyElementsOf(ids);

        // El rastro: una fila por corrida, cada una con su persona, y la primera sin terminar.
        assertThat(dsl.fetch(
                                "SELECT persona, publicados, terminada_en IS NOT NULL AS fin FROM {0} ORDER BY iniciada_en",
                                CORRIDAS)
                        .map(f -> f.get(0) + " " + f.get(1) + " " + f.get(2)))
                .containsExactly("operador.uno 3 false", "operador.dos 3 true");
    }

    @Test
    @DisplayName("se corta dos veces, la segunda sin publicar ninguno: la tercera no vuelve a empezar")
    void seCortaDosVeces() {
        var ids = List.of(publicado(TIPO, 1), publicado(TIPO, 2), publicado(TIPO, 3));
        var envios = new AtomicInteger();
        KafkaTemplate<String, String> seCorta = spy(kafka);
        Mockito.doAnswer(inv -> {
                    if (envios.incrementAndGet() >= 3) {
                        throw new IllegalStateException("se corto (prueba)");
                    }
                    return inv.callRealMethod();
                })
                .when(seCorta)
                .send(any(Message.class));

        assertThat(reenvio(seCorta).publicar(pedido, 3, "operador.uno", MOTIVO).publicados())
                .isEqualTo(2);
        assertThat(reenvio(seCorta).publicar(pedido, 3, "operador.uno", MOTIVO).publicados())
                .isZero();
        assertThat(reenvio(kafka).publicar(pedido, 3, "operador.uno", MOTIVO).publicados())
                .isEqualTo(1);
        assertThat(reenviados(TIPO, ids)).containsExactlyElementsOf(ids);
    }

    @Test
    @DisplayName("mas de una pagina: salen todos, en orden y sin repetir, aunque compartan la hora")
    void variasPaginas() {
        dsl.execute(
                """
                INSERT INTO {0} (tipo, agregado, agregado_id, payload, correlation_id, ocurrido_en, estado)
                SELECT {1}, 'devengo', gen_random_uuid(), '{}', gen_random_uuid(), {2} + (i / 7) * interval '1 second',
                       'PUBLICADO'
                  FROM generate_series(1, 1203) i
                """,
                EVENTOS, DSL.val(TIPO), DSL.val(desde));
        var ids = dsl.fetch("SELECT id FROM {0} ORDER BY ocurrido_en, id", EVENTOS)
                .getValues(0, UUID.class);

        assertThat(reenvio(kafka).publicar(pedido, 1203, "operador.uno", MOTIVO).publicados())
                .isEqualTo(1203);
        assertThat(reenviados(TIPO, ids)).containsExactlyElementsOf(ids);
    }
}
