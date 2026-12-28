package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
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
 * CU-162 · una persona de soporte decide a quien le corresponde el dinero retenido. Una sola vez, con un motivo que el
 * cliente lee, y sin ser parte. Este servicio no mueve dinero: publica la decision y publicidad se la pide al nucleo.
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
    private final CU160Conversar conversar;
    private final AvanceDelTicket avance;
    private final ArmadoDeTickets vistas;

    public CU162ResolverReclamoDeEntrega(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            ReclamoDeEntregaRepositorio reclamos,
            MiembrosDelSocio miembros,
            CU160Conversar conversar,
            AvanceDelTicket avance,
            ArmadoDeTickets vistas) {
        this.tx = tx;
        this.tickets = tickets;
        this.reclamos = reclamos;
        this.miembros = miembros;
        this.conversar = conversar;
        this.avance = avance;
        this.vistas = vistas;
    }

    public VistaEnAtencion resolver(UUID ticketId, Resolucion resolucion, String motivo, ContextoSesion ctx) {
        UUID yo = ctx.usuarioId();
        String texto = motivo.strip();
        if (texto.isEmpty()) {
            throw ErroresDeSoporte.mensajeVacio("Contale al cliente por que se resolvio asi.");
        }
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            var t = tickets.ajeno(dsl, ticketId, yo, true).orElseThrow(ErroresDeSoporte::noEncontrado);
            var r = reclamos.bloquearDelTicket(dsl, ticketId).orElseThrow(ErroresDeSoporte::noEncontrado);
            if (yaEsta(r, resolucion, yo)) {
                return vistas.enAtencion(dsl, t, yo, ahora);
            }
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

            r.setEstado("RESUELTO");
            r.setResolucion(resolucion.name());
            r.setMotivoResolucion(texto);
            r.setResueltoPor(yo);
            r.setResueltoEn(ahora);
            r.store();
            var correlacion = TransaccionDelChat.correlacion(ctx);
            reclamos.publicarResolucion(dsl, r, correlacion);

            conversar.agregar(dsl, t, Lado.SOPORTE, yo, UUID.randomUUID(), texto, null, ahora, correlacion);
            String antes = t.getEstado();
            t.setEstado("RESUELTO");
            t.setPausadoDesde(null);
            t.setResueltoEn(ahora);
            avance.registrar(
                    dsl,
                    t,
                    "ESTADO",
                    yo,
                    Map.of("de", antes, "a", "RESUELTO", "motivo", "Reclamo de entrega: " + resolucion.name()),
                    true,
                    ahora,
                    correlacion);
            return vistas.enAtencion(dsl, t, yo, ahora);
        });
    }

    /** Un reintento del mismo operador con la misma decision: se devuelve lo que quedo, sin otro evento. */
    private static boolean yaEsta(ReclamoEntregaRecord r, Resolucion resolucion, UUID yo) {
        return "RESUELTO".equals(r.getEstado())
                && resolucion.name().equals(r.getResolucion())
                && yo.equals(r.getResueltoPor());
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
