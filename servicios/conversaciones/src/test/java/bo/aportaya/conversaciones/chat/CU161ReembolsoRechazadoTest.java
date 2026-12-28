package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.soporte.AnotarReembolsoRechazado;
import bo.aportaya.conversaciones.aplicacion.soporte.AnotarReembolsoRechazado.Rechazo;
import bo.aportaya.conversaciones.aplicacion.soporte.AvanceDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.PlazosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.TitularDelTicket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte;
import bo.aportaya.conversaciones.dominio.soporte.HorarioDeAtencion;
import bo.aportaya.conversaciones.infraestructura.soporte.HistorialDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** CU-161 · el reembolso pedido desde un caso se rechazo (R-BIL-58): nota interna y el caso vuelve a quien lo atiende. */
class CU161ReembolsoRechazadoTest extends BaseDeSoporte {

    private AnotarReembolsoRechazado notas;

    @BeforeEach
    void armarNotas() {
        var p = parametros();
        var horario = new HorarioDeAtencion(
                Set.copyOf(p.dias()), p.desde(), p.hasta(), ZoneId.of("America/La_Paz"), dia -> false);
        var historial = new HistorialDelTicketRepositorio();
        var avance = new AvanceDelTicket(
                historial, new StaticListableBeanFactory().getBeanProvider(DifusionDeSoporte.class));
        notas = new AnotarReembolsoRechazado(
                tx, new TicketRepositorio(), historial, new PlazosDelTicket(p, horario), avance);
    }

    private static Rechazo rechazo(UUID ticket, UUID quien) {
        return new Rechazo(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), ticket, false, quien);
    }

    @Test
    @DisplayName(
            "Dado un ticket resuelto desde el que se pidió un reembolso · Cuando llega el aviso de que se rechazó · Entonces queda una nota, vuelve a quien lo atendía y la persona no recibe mensaje")
    void devuelveElResuelto() {
        UUID persona = usuario();
        UUID operador = usuario();
        UUID ticket = tomadoPor(persona, operador);
        atender.cambiarEstado(ticket, "RESUELTO", "Pedimos la devolucion.", como(operador));
        int mensajes =
                contar("SELECT count(*)::int FROM conversaciones.mensaje_ticket WHERE ticket_atencion_id = ?", ticket);
        var aviso = rechazo(ticket, usuario());

        assertThat(notas.anotar(aviso)).isTrue();
        assertThat(notas.anotar(aviso)).isFalse(); // el mismo mensaje otra vez
        assertThat(notas.anotar(new Rechazo(
                        UUID.randomUUID(),
                        aviso.correlationId(),
                        aviso.reembolsoId(),
                        ticket,
                        false,
                        aviso.rechazadoPor())))
                .isFalse(); // el mismo reembolso en otro mensaje

        assertThat(contar("SELECT count(*)::int FROM conversaciones.nota_ticket WHERE ticket_atencion_id = ?", ticket))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM conversaciones.ticket_atencion
                         WHERE id = ? AND estado = 'EN_ATENCION' AND asignado_a = ? AND resuelto_en IS NULL
                        """,
                        ticket,
                        operador))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM conversaciones.mensaje_ticket WHERE ticket_atencion_id = ?", ticket))
                .isEqualTo(mensajes);
    }

    @Test
    @DisplayName(
            "Dado un ticket cerrado desde el que se pidió un reembolso · Cuando llega el aviso de que se rechazó · Entonces solo se le agrega la nota y sigue cerrado")
    void cerrado() {
        UUID operador = usuario();
        UUID ticket = tomadoPor(usuario(), operador);
        atender.cambiarEstado(ticket, "RESUELTO", "Listo.", como(operador));
        atender.cambiarEstado(ticket, "CERRADO", null, como(operador));

        assertThat(notas.anotar(rechazo(ticket, operador))).isTrue();

        assertThat(contar(
                        "SELECT count(*)::int FROM conversaciones.ticket_atencion WHERE id = ? AND estado = 'CERRADO'",
                        ticket))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · un caso que no existe queda sin marcar; el titular se contesta sin revelar lo ajeno")
    void inexistenteYTitular() {
        UUID persona = usuario();
        UUID ticket = ticketDe(persona);
        var titular = new TitularDelTicket(tx, new TicketRepositorio());

        assertThat(titular.esDe(ticket, persona, como(persona))).isTrue();
        assertThat(titular.esDe(ticket, usuario(), como(persona))).isFalse();
        assertThat(titular.esDe(UUID.randomUUID(), persona, como(persona))).isFalse();
        var perdido = rechazo(UUID.randomUUID(), persona);
        assertThatThrownBy(() -> notas.anotar(perdido)).isInstanceOf(IllegalArgumentException.class);
        assertThat(contar(
                        "SELECT count(*)::int FROM conversaciones.evento_consumido WHERE id_evento = ?",
                        perdido.eventoId()))
                .isZero();
    }
}
