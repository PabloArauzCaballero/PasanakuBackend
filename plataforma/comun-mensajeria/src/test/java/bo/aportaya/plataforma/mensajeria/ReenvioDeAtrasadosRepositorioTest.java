package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.spy;

import bo.aportaya.plataforma.mensajeria.ReenvioDeAtrasados.NoSePuede;
import bo.aportaya.plataforma.mensajeria.ReenvioDeAtrasados.Pedido;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.Mockito;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.Message;

/** Volver a mandar al mayor lo que Kafka ya no guarda: el mensaje vencido, la confirmacion y el rastro. */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ReenvioDeAtrasadosRepositorioTest extends BaseDeReenvio {

    @Test
    @DisplayName("el mensaje original vencio en Kafka: vuelve desde la bandeja, a su tema propio, con el mismo sobre")
    void mensajeVencidoDeVerdad() throws Exception {
        UUID id = publicado(TIPO, 1);
        var fila = dsl.selectFrom(EVENTOS).fetchOne();
        kafka.send(EnvelopeDeEvento.construir(fila, ESQUEMA)).get(30, TimeUnit.SECONDS);
        var original = leer(TEMA).get(0);
        long limite = System.nanoTime() + Duration.ofSeconds(90).toNanos();
        while (!leer(TEMA).isEmpty()) {
            assertThat(System.nanoTime())
                    .as("Kafka no vencio el mensaje a tiempo")
                    .isLessThan(limite);
            Thread.sleep(300);
        }

        var r = reenvio(kafka).publicar(pedido, 1, "operador.uno", MOTIVO);

        assertThat(r.terminada()).isTrue();
        assertThat(leer(TEMA))
                .as("al tema comun no vuelve nada: lo leen los que mandan avisos")
                .isEmpty();
        var vuelto = leer(TEMA + ReenvioDeAtrasados.SUFIJO).stream()
                .filter(x -> cabeceras(x).get("event_id").equals(id.toString()))
                .toList();
        assertThat(vuelto).hasSize(1);
        assertThat(vuelto.get(0).key()).isEqualTo(original.key());
        assertThat(vuelto.get(0).value()).isEqualTo(original.value());
        assertThat(cabeceras(vuelto.get(0))).isEqualTo(cabeceras(original)).containsKey("causation_id");
        assertThat(dsl.fetchValue("SELECT estado FROM {0}", EVENTOS)).isEqualTo("PUBLICADO");
    }

    @Test
    @DisplayName("contar no escribe nada, y si el numero confirmado no es el de hoy no se publica ninguno")
    void sinConfirmarNo() {
        var ids = List.of(publicado(TIPO, 1), publicado(TIPO, 2), publicado(REVERSA, 3));

        var c = reenvio(kafka).contar(pedido);
        assertThat(c.total()).isEqualTo(3);
        assertThat(c.porTipo()).containsEntry(TIPO, 2).containsEntry(REVERSA, 1);
        assertThat(c.faltaDesdeElCorte()).isEmpty();
        for (int confirmados : new int[] {2, 4, -1}) {
            assertThatThrownBy(() -> reenvio(kafka).publicar(pedido, confirmados, "operador.uno", MOTIVO))
                    .isInstanceOf(NoSePuede.class);
        }
        assertThatThrownBy(() -> reenvio(kafka).publicar(pedido, 3, " ", MOTIVO))
                .isInstanceOf(NoSePuede.class);
        assertThatThrownBy(() -> reenvio(kafka).publicar(pedido, 3, "operador.uno", "corto"))
                .isInstanceOf(NoSePuede.class);

        assertThat(dsl.fetchCount(CORRIDAS)).isZero();
        crearTema(TIPO);
        assertThat(reenviados(TIPO, ids)).isEmpty();
    }

    @Test
    @DisplayName("no reenvia un tipo sin quien lo lea, un rango al reves o abierto al futuro, ni lo que nunca salio")
    void pedidosQueNo() {
        publicado(TIPO, 1);
        var r = reenvio(kafka);
        for (Pedido malo : List.of(
                new Pedido(Set.of("tarifas.otra_cosa"), desde, desde.plusDays(1)),
                new Pedido(Set.of(), desde, desde.plusDays(1)),
                new Pedido(Set.of(TIPO), desde, desde),
                new Pedido(Set.of(TIPO), desde, OffsetDateTime.now().plusDays(1)))) {
            assertThatThrownBy(() -> r.contar(malo)).isInstanceOf(NoSePuede.class);
        }
        // Lo que sigue en la bandeja lo manda el relevo; el borde de arriba no entra y el de abajo si.
        dsl.execute("UPDATE {0} SET estado = 'PENDIENTE'", EVENTOS);
        publicado(TIPO, 0);
        publicado(TIPO, 24 * 60);
        assertThat(r.contar(pedido).total()).isEqualTo(1);
    }

    @Test
    @DisplayName("con el rol del servicio: la corrida entera anda, y quien y por que no se reescriben")
    void conElRolDelServicio() {
        publicado(TIPO, 1);
        dsl.transaction(t -> {
            t.dsl().execute("SET LOCAL ROLE svc_tarifas");
            var r = new ReenvioDeAtrasados(ESQUEMA, t.dsl(), kafka, Set.of(TIPO, REVERSA), Duration.ofSeconds(20));
            assertThat(r.publicar(pedido, 1, "operador.uno", MOTIVO).terminada())
                    .isTrue();
        });
        for (String columna : List.of("persona", "motivo", "tipos")) {
            assertThatThrownBy(() -> dsl.transaction(t -> {
                        t.dsl().execute("SET LOCAL ROLE svc_tarifas");
                        t.dsl().execute("UPDATE {0} SET {1} = 'otra cosa distinta'", CORRIDAS, DSL.name(columna));
                    }))
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("permission denied");
        }
    }

    @Test
    @DisplayName("el proceso de una vez: 0 si lo hizo, 3 si no se podia o se corto")
    void codigosDeSalida() {
        publicado(TIPO, 1);
        assertThat(proceso(kafka, ReenvioPorArranque.Accion.CONTAR, -1)).isZero();
        assertThat(proceso(kafka, ReenvioPorArranque.Accion.PUBLICAR, -1)).isEqualTo(3);
        KafkaTemplate<String, String> nunca = spy(kafka);
        Mockito.doThrow(new IllegalStateException("sin broker (prueba)"))
                .when(nunca)
                .send(any(Message.class));
        assertThat(proceso(nunca, ReenvioPorArranque.Accion.PUBLICAR, 1)).isEqualTo(3);
        assertThat(proceso(kafka, ReenvioPorArranque.Accion.PUBLICAR, 1)).isZero();
    }

    private int proceso(KafkaTemplate<String, String> plantilla, ReenvioPorArranque.Accion accion, int cantidad) {
        return new ReenvioPorArranque(reenvio(plantilla), accion, pedido, cantidad, "operador.uno", MOTIVO, false, null)
                .correr();
    }
}
