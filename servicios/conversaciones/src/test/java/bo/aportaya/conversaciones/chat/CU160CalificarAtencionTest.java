package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La encuesta corta al cerrar, contra PostgreSQL real. */
class CU160CalificarAtencionTest extends BaseDeSoporte {

    private UUID atendidoYCerrado(UUID persona, UUID operador) {
        UUID t = tomadoPor(persona, operador);
        escribe(t, Lado.SOPORTE, operador, "ya esta");
        pedir.cerrar(t, como(persona));
        return t;
    }

    @Test
    @DisplayName("Dado un ticket atendido y cerrado · Cuando la persona lo califica dos veces igual"
            + " · Entonces queda una sola calificación y soporte la ve en la ficha")
    void unaSola() {
        UUID persona = usuario();
        UUID operador = usuario();
        UUID t = atendidoYCerrado(persona, operador);
        assertThat(pedir.ver(t, como(persona)).sePuedeCalificar()).isTrue();

        var primera = calificar.calificar(t, 4, "  Rapido  ", como(persona));
        var segunda = calificar.calificar(t, 4, "Rapido", como(persona));

        assertThat(primera.sePuedeCalificar()).isFalse();
        assertThat(segunda.encuesta()).isEqualTo(primera.encuesta());
        assertThat(bandeja.ver(t, IP, como(operador)).comun().encuesta())
                .satisfies(e -> assertThat(e.puntaje()).isEqualTo(4))
                .satisfies(e -> assertThat(e.comentario()).isEqualTo("Rapido"));
        assertThat(contar("SELECT count(*) FROM conversaciones.encuesta_ticket WHERE ticket_atencion_id = ?", t))
                .isEqualTo(1);
        CU160PedirAyudaTest.rechaza(() -> calificar.calificar(t, 1, null, como(persona)), "AP-CU160-09");
    }

    @Test
    @DisplayName("Dado un ticket abierto, o que nadie contestó · Cuando la persona lo califica"
            + " · Entonces recibe 409 AP-CU160-10")
    void noCalificable() {
        UUID persona = usuario();
        UUID abierto = tomadoPor(persona, usuario());
        UUID sinRespuesta = ticketDe(persona);
        pedir.cerrar(sinRespuesta, como(persona));

        for (UUID t : new UUID[] {abierto, sinRespuesta}) {
            assertThat(pedir.ver(t, como(persona)).sePuedeCalificar()).isFalse();
            CU160PedirAyudaTest.rechaza(() -> calificar.calificar(t, 5, null, como(persona)), "AP-CU160-10");
        }
    }

    @Test
    @DisplayName(
            "Rechaza: el ticket de otra persona es 404, y R-TKT-06 no deja calificar uno abierto ni salirse de 1 a 5")
    void ajenoYBase() {
        UUID persona = usuario();
        UUID t = atendidoYCerrado(persona, usuario());
        assertThatThrownBy(() -> calificar.calificar(t, 5, null, como(usuario())))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);

        String alta =
                """
                INSERT INTO conversaciones.encuesta_ticket (id, ticket_atencion_id, puntaje, creada_en)
                VALUES (gen_random_uuid(), ?, ?, now())
                """;
        assertThatThrownBy(() -> dslFixtura.execute(alta, ticketDe(persona), 3)).hasMessageContaining("R-TKT-06");
        assertThatThrownBy(() -> dslFixtura.execute(alta, t, 6)).hasMessageContaining("ck_encuesta_ticket_escala");
    }

    @Test
    @DisplayName("concurrencia: dos calificaciones distintas a la vez dejan una sola")
    void aLaVez() throws Exception {
        UUID persona = usuario();
        UUID t = atendidoYCerrado(persona, usuario());

        var r = CU152LimiteConcurrenteTest.enParalelo(2, i -> () -> calificar.calificar(t, i + 1, null, como(persona)));

        assertThat(r.stream().filter(VistaTicket.class::isInstance)).hasSize(1);
        assertThat(r.stream().filter(Throwable.class::isInstance).map(e -> codigo((Throwable) e)))
                .containsExactly("AP-CU160-09");
    }
}
