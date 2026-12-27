package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.dominio.soporte.EstadoDeTicket;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.HistorialDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-161 · se rechazo el reembolso de una cuota que se habia pedido desde un caso de soporte (R-BIL-58): queda una nota interna
 * y el caso vuelve a quien lo atiende. La persona no recibe la nota ni un mensaje; contestarle lo decide el operador. Un caso
 * cerrado no se reabre (R-TKT-02): queda solo la nota.
 */
@Service
public class AnotarReembolsoRechazado {

    static final String CONSUMIDOR = "conversaciones.reembolso-rechazado";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000001612");

    private final TransaccionDelChat tx;
    private final Consumidos consumidos = new Consumidos("conversaciones");
    private final TicketRepositorio tickets;
    private final HistorialDelTicketRepositorio historial;
    private final PlazosDelTicket plazos;
    private final AvanceDelTicket avance;

    public AnotarReembolsoRechazado(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            HistorialDelTicketRepositorio historial,
            PlazosDelTicket plazos,
            AvanceDelTicket avance) {
        this.tx = tx;
        this.tickets = tickets;
        this.historial = historial;
        this.plazos = plazos;
        this.avance = avance;
    }

    /** @return {@code false} si ese aviso, o ese reembolso, ya habia dejado su nota. */
    public boolean anotar(Rechazo r) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(r.correlationId().toString()));
        return tx.ejecutar(ctx, dsl -> {
            if (!consumidos.registrar(dsl, r.eventoId(), CONSUMIDOR)) {
                return false;
            }
            var t = tickets.ajeno(dsl, r.ticketId(), PROCESO, true)
                    // Sin marcar nada: el mensaje termina en la cola de los que no se pudieron procesar.
                    .orElseThrow(() -> new IllegalArgumentException(
                            "El reembolso " + r.reembolsoId() + " nombra un caso que no existe"));
            // La nota la firma quien rechazo (la columna exige una persona) y el reembolso es su identificador de cliente.
            if (historial.notaPorIdCliente(dsl, r.rechazadoPor(), r.reembolsoId()).isPresent()) {
                return false;
            }
            var ahora = tx.ahora();
            historial.anotar(dsl, t.getId(), r.rechazadoPor(), r.reembolsoId(), texto(r), ahora);
            avance.registrar(dsl, t, "NOTA", null, Map.of(), false, ahora, TransaccionDelChat.correlacion(ctx));
            devolver(dsl, t, ahora, ctx);
            return true;
        });
    }

    private void devolver(DSLContext dsl, TicketAtencionRecord t, OffsetDateTime ahora, ContextoSesion ctx) {
        var antes = EstadoDeTicket.valueOf(t.getEstado());
        if (antes == EstadoDeTicket.RESUELTO) {
            t.setEstado(EstadoDeTicket.EN_ATENCION.name());
            plazos.reabrir(t, ahora);
        } else if (antes == EstadoDeTicket.ESPERANDO_PERSONA) {
            t.setEstado(EstadoDeTicket.EN_ATENCION.name());
            plazos.reanudar(t, ahora);
        } else {
            return;
        }
        var cambio = Map.of("de", antes.name(), "a", EstadoDeTicket.EN_ATENCION.name());
        avance.registrar(dsl, t, "ESTADO", null, cambio, true, ahora, TransaccionDelChat.correlacion(ctx));
    }

    private static String texto(Rechazo r) {
        return (r.retirado()
                        ? "Aviso automático: la persona retiró el reembolso de cuota que se había pedido desde este caso."
                        : "Aviso automático: se rechazó el reembolso de cuota que se había pedido desde este caso.")
                + " Reembolso " + r.reembolsoId() + ". Revisalo antes de contestar.";
    }

    public record Rechazo(
            UUID eventoId,
            UUID correlationId,
            UUID reembolsoId,
            UUID ticketId,
            boolean retirado,
            UUID rechazadoPor) {}
}
