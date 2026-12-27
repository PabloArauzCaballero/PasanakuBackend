package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.plataforma.mensajeria.ApartadoDeEventos.NoSePuede;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jooq.DSLContext;
import org.jooq.Table;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.messaging.Message;

/** 166 · apartar un aviso que no sale nunca: motivo, dos personas distintas, y se puede deshacer. */
class ApartadoDeEventosRepositorioTest extends BaseDePruebaMensajeria {

    private static final String MOTIVO = "el aviso supera el limite de Kafka";
    private static final Table<?> EVENTOS = DSL.table(DSL.name(ESQUEMA, "evento_dominio"));
    private static final Table<?> APARTADOS = DSL.table(DSL.name(ESQUEMA, "evento_apartado"));

    private final UUID caso = UUID.randomUUID();
    private final List<String> publicados = new ArrayList<>();
    private final ApartadoDeEventos apartado = new ApartadoDeEventos(ESQUEMA, dsl);
    private UUID primero;
    private UUID segundo;

    @BeforeEach
    void unCasoTrabado() {
        primero = emitir("1");
        segundo = emitir("2");
        dsl.execute(
                "UPDATE {0} SET estado = 'FALLIDO', intentos = 10, ultimo_error = 'demasiado grande' WHERE id = {1}",
                EVENTOS, DSL.val(primero));
    }

    @AfterEach
    void limpiarApartados() {
        // Antes que limpiarEventos: la tabla apunta al aviso.
        dsl.deleteFrom(APARTADOS).execute();
    }

    private UUID emitir(String n) {
        new Outbox(ESQUEMA)
                .emitir(
                        dsl,
                        new EventoDominio(
                                "nucleo_financiero.evento_de_prueba",
                                "prueba",
                                caso,
                                Map.of("n", n),
                                UUID.randomUUID()));
        return (UUID) dsl.fetchValue(
                "SELECT id FROM {0} WHERE agregado_id = {1} AND payload->>'n' = {2}",
                EVENTOS, DSL.val(caso), DSL.val(n));
    }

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

    @Test
    @DisplayName("propone una y confirma otra: el aviso queda apartado, se ve lo que se suelta, y el caso sigue")
    void dosPersonas() {
        var propuesta = apartado.proponer(primero, "operador.uno", MOTIVO);
        assertThat(propuesta.sueltos()).extracting(ApartadoDeEventos.Aviso::id).containsExactly(segundo);
        relevar();
        assertThat(publicados).as("proponer no suelta nada").isEmpty();

        assertThat(apartado.confirmar(primero, "operador.dos").aviso().estado()).isEqualTo("APARTADO");
        relevar();
        assertThat(publicados).containsExactly("2");
    }

    @Test
    @DisplayName("la misma persona no puede confirmar lo que propuso, tampoco escrita de otra forma")
    void unaSolaPersonaNo() {
        apartado.proponer(primero, "operador.uno", MOTIVO);

        assertThatThrownBy(() -> apartado.confirmar(primero, " Operador.UNO ")).isInstanceOf(NoSePuede.class);
        assertThatThrownBy(() ->
                        dsl.execute("UPDATE {0} SET confirmado_por = 'Operador.Uno', confirmado_en = now()", APARTADOS))
                .as("la tabla tampoco lo admite, aunque alguien saltee el proceso")
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("evtapart_dos");
        assertThat(filaDe(primero).get("estado")).isEqualTo("FALLIDO");
    }

    @Test
    @DisplayName("sin motivo, sin persona o sin propuesta no se aparta")
    void faltaAlgo() {
        assertThatThrownBy(() -> apartado.proponer(primero, "operador.uno", " corto "))
                .isInstanceOf(NoSePuede.class);
        assertThatThrownBy(() -> apartado.proponer(primero, " ", MOTIVO)).isInstanceOf(NoSePuede.class);
        assertThatThrownBy(() -> apartado.confirmar(primero, "operador.dos")).isInstanceOf(NoSePuede.class);
        assertThat(dsl.fetchCount(APARTADOS)).isZero();
    }

    @Test
    @DisplayName("volver a la espera: el aviso sale en su lugar, antes que el posterior que todavia no salio")
    void volver() {
        apartado.proponer(primero, "operador.uno", MOTIVO);
        apartado.confirmar(primero, "operador.dos");

        apartado.volver(primero, "operador.uno", "se amplio el limite de Kafka");
        relevar();

        assertThat(publicados).containsExactly("1", "2");
        assertThat(dsl.fetchValue("SELECT vuelto_por FROM {0}", APARTADOS)).isEqualTo("operador.uno");
    }

    @Test
    @DisplayName("si el posterior ya salio, volver lo dice: el aviso va a llegar despues")
    void volverTarde() {
        apartado.proponer(primero, "operador.uno", MOTIVO);
        apartado.confirmar(primero, "operador.dos");
        relevar();

        assertThat(apartado.volver(primero, "operador.dos", "se amplio el limite de Kafka")
                        .yaSalieron())
                .isEqualTo(1);
        // Deshecho, se puede volver a proponer: queda una fila por cada vez.
        relevar();
        assertThat(publicados).containsExactly("2", "1");
    }

    @Test
    @DisplayName("una propuesta sin confirmar se cierra sin tocar el aviso, y se puede proponer de nuevo")
    void retirarLaPropuesta() {
        apartado.proponer(primero, "operador.uno", MOTIVO);
        assertThatThrownBy(() -> apartado.proponer(primero, "operador.dos", MOTIVO))
                .isInstanceOf(NoSePuede.class);

        apartado.volver(primero, "operador.dos", "ya no hace falta apartarlo");

        assertThat(filaDe(primero).get("estado")).isEqualTo("FALLIDO");
        assertThat(filaDe(primero).get("intentos", Integer.class)).isEqualTo(10);
        apartado.proponer(primero, "operador.dos", MOTIVO);
    }

    @Test
    @DisplayName("no se aparta lo que no esta trabado: nunca fallo, esta saliendo o ya salio entre los dos pasos")
    void loQueNoEstaTrabado() {
        assertThatThrownBy(() -> apartado.proponer(segundo, "operador.uno", MOTIVO))
                .isInstanceOf(NoSePuede.class);
        apartado.proponer(primero, "operador.uno", MOTIVO);
        for (String estado : List.of("TOMADO", "PUBLICADO")) {
            dsl.execute("UPDATE {0} SET estado = {1} WHERE id = {2}", EVENTOS, DSL.val(estado), DSL.val(primero));
            assertThatThrownBy(() -> apartado.confirmar(primero, "operador.dos"))
                    .isInstanceOf(NoSePuede.class);
            assertThat(filaDe(primero).get("estado")).isEqualTo(estado);
        }
    }

    @Test
    @DisplayName("con el rol del servicio: el recorrido entero anda, y lo ya propuesto no se puede reescribir")
    void conElRolDelServicio() {
        dsl.transaction(t -> {
            DSLContext tx = t.dsl();
            tx.execute("SET LOCAL ROLE svc_nucleo_financiero");
            var comoServicio = new ApartadoDeEventos(ESQUEMA, tx);
            comoServicio.proponer(primero, "operador.uno", MOTIVO);
            comoServicio.confirmar(primero, "operador.dos");
            comoServicio.volver(primero, "operador.dos", "se amplio el limite de Kafka");
        });
        assertThatThrownBy(() -> dsl.transaction(t -> {
                    t.dsl().execute("SET LOCAL ROLE svc_nucleo_financiero");
                    t.dsl().execute("UPDATE {0} SET motivo = 'otro motivo distinto'", APARTADOS);
                }))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("permission denied");
    }

    @Test
    @DisplayName("el proceso de una vez: 0 si lo hizo, 3 si no se podia, y VER no cambia nada")
    void codigosDeSalida() {
        assertThat(proceso(ApartadoPorArranque.Accion.VER, "", "")).isZero();
        assertThat(proceso(ApartadoPorArranque.Accion.CONFIRMAR, "operador.dos", ""))
                .isEqualTo(3);
        assertThat(proceso(ApartadoPorArranque.Accion.PROPONER, "operador.uno", MOTIVO))
                .isZero();
        assertThat(filaDe(primero).get("estado")).isEqualTo("FALLIDO");
        assertThat(proceso(ApartadoPorArranque.Accion.CONFIRMAR, "operador.dos", ""))
                .isZero();
        assertThat(filaDe(primero).get("estado")).isEqualTo("APARTADO");
        assertThat(proceso(ApartadoPorArranque.Accion.VOLVER, "operador.dos", "se amplio el limite"))
                .isZero();
        assertThat(filaDe(primero).get("estado")).isEqualTo("PENDIENTE");
    }

    private int proceso(ApartadoPorArranque.Accion accion, String persona, String motivo) {
        return new ApartadoPorArranque(apartado, accion, primero, persona, motivo, false, null).correr();
    }
}
