package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.generado.tables.records.ReclamoEntregaRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.ReclamoDeEntregaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-162 · quien atiende el ticket PROPONE a quien le corresponde el dinero retenido, con un motivo que el cliente va a
 * leer y sin ser parte. Proponer no mueve dinero, no publica nada ni cambia el ticket: lo confirma otra persona
 * ({@link CU162ConfirmarReclamoDeEntrega}).
 */
@Service
public class CU162ResolverReclamoDeEntrega {

    /** Las dos salidas, y ninguna otra. */
    public enum Resolucion {
        NEGOCIO,
        CLIENTE
    }

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final ReclamoDeEntregaRepositorio reclamos;
    private final MiembrosDelSocio miembros;
    private final AvanceDelTicket avance;
    private final ArmadoDeTickets vistas;

    public CU162ResolverReclamoDeEntrega(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            ReclamoDeEntregaRepositorio reclamos,
            MiembrosDelSocio miembros,
            AvanceDelTicket avance,
            ArmadoDeTickets vistas) {
        this.tx = tx;
        this.tickets = tickets;
        this.reclamos = reclamos;
        this.miembros = miembros;
        this.avance = avance;
        this.vistas = vistas;
    }

    public VistaEnAtencion proponer(UUID ticketId, Resolucion resolucion, String motivo, ContextoSesion ctx) {
        UUID yo = ctx.usuarioId();
        String texto = motivo.strip();
        if (texto.isEmpty()) {
            throw ErroresDeSoporte.mensajeVacio("Contale al cliente por que se resolvio asi.");
        }
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            var t = tickets.ajeno(dsl, ticketId, yo, true).orElseThrow(ErroresDeSoporte::noEncontrado);
            var r = reclamos.bloquearDelTicket(dsl, ticketId).orElseThrow(ErroresDeSoporte::noEncontrado);
            if (!ReclamoDelTicket.abierto(r)) {
                throw ErroresDeSoporte.reclamoTerminado();
            }
            if (!yo.equals(t.getAsignadoA())) {
                throw ErroresDeSoporte.deOtroOperador();
            }
            if (yo.equals(r.getAbiertoPor())
                    || miembros.rolActivo(r.getSocioComercialId(), yo).isPresent()) {
                throw ErroresDeSoporte.resuelveUnaParte();
            }
            exigirQueElClienteTuvoSuPlazo(r, resolucion, ahora);

            // Con la precondicion en la escritura: solo si no hay otra propuesta esperando.
            if (!reclamos.proponer(dsl, r.getId(), resolucion.name(), texto, yo, ahora)) {
                if (resolucion.name().equals(r.getPropuestaResolucion()) && yo.equals(r.getPropuestaPor())) {
                    return vistas.enAtencion(dsl, t, yo, ahora);
                }
                throw ErroresDeSoporte.propuestaPendiente();
            }
            avance.registrar(
                    dsl,
                    t,
                    "ESTADO",
                    yo,
                    Map.of(
                            "de",
                            t.getEstado(),
                            "a",
                            t.getEstado(),
                            "motivo",
                            "Propuesta de resolucion del reclamo de entrega: " + resolucion.name()),
                    false,
                    ahora,
                    TransaccionDelChat.correlacion(ctx));
            return vistas.enAtencion(dsl, t, yo, ahora);
        });
    }

    /** Debido proceso (regla 91.4): decidir en contra del cliente exige haberlo escuchado, o que se le pase el plazo. */
    private static void exigirQueElClienteTuvoSuPlazo(
            ReclamoEntregaRecord r, Resolucion resolucion, OffsetDateTime ahora) {
        if (resolucion == Resolucion.NEGOCIO
                && r.getRespondidoEn() == null
                && !ahora.isAfter(r.getVenceRespuestaEn())) {
            throw ErroresDeSoporte.clienteEnPlazo();
        }
    }
}
