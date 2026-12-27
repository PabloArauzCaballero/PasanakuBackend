package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega.Resolucion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.dominio.soporte.SegundoFactorDeReclamo;
import bo.aportaya.conversaciones.infraestructura.soporte.ReclamoDeEntregaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-162 · otra persona, con RECLAMO_DE_ENTREGA_CONFIRMAR, confirma o rechaza la resolucion propuesta. Recien
 * al confirmar se publica la decision; este servicio no mueve dinero. Rechazar no mueve nada y alcanza una persona.
 */
@Service
public class CU162ConfirmarReclamoDeEntrega {

    private final SegundoFactorDeReclamo segundoFactor;

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final ReclamoDeEntregaRepositorio reclamos;
    private final MiembrosDelSocio miembros;
    private final CU160Conversar conversar;
    private final AvanceDelTicket avance;
    private final ArmadoDeTickets vistas;

    public CU162ConfirmarReclamoDeEntrega(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            ReclamoDeEntregaRepositorio reclamos,
            MiembrosDelSocio miembros,
            CU160Conversar conversar,
            AvanceDelTicket avance,
            ArmadoDeTickets vistas,
            SegundoFactorDeReclamo segundoFactor) {
        this.tx = tx;
        this.tickets = tickets;
        this.reclamos = reclamos;
        this.miembros = miembros;
        this.conversar = conversar;
        this.avance = avance;
        this.vistas = vistas;
        this.segundoFactor = segundoFactor;
    }

    /** {@code resolucion}: lo que quien confirma vio; si la propuesta cambio, no confirma otra cosa sin saberlo. */
    public VistaEnAtencion confirmar(UUID ticketId, Resolucion resolucion, String evidenciaMfa, ContextoSesion ctx) {
        UUID yo = ctx.usuarioId();
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            var t = tickets.ajeno(dsl, ticketId, yo, true).orElseThrow(ErroresDeSoporte::noEncontrado);
            var r = reclamos.bloquearDelTicket(dsl, ticketId).orElseThrow(ErroresDeSoporte::noEncontrado);
            if ("RESUELTO".equals(r.getEstado())
                    && resolucion.name().equals(r.getResolucion())
                    && yo.equals(r.getResueltoPor())) {
                return vistas.enAtencion(dsl, t, yo, ahora);
            }
            if (!ReclamoDelTicket.abierto(r)) {
                throw ErroresDeSoporte.reclamoTerminado();
            }
            if (r.getPropuestaPor() == null || !resolucion.name().equals(r.getPropuestaResolucion())) {
                throw ErroresDeSoporte.sinEsaPropuesta();
            }
            if (yo.equals(r.getPropuestaPor())) {
                throw ErroresDeSoporte.confirmaOtraPersona();
            }
            if (yo.equals(r.getAbiertoPor())
                    || miembros.rolActivo(r.getSocioComercialId(), yo).isPresent()) {
                throw ErroresDeSoporte.resuelveUnaParte();
            }
            if (!segundoFactor.confirma(
                    evidenciaMfa, yo, r.getId(), r.getMonto(), r.getMoneda().trim())) {
                throw ErroresDeSoporte.sinSegundoFactor();
            }
            String texto = r.getPropuestaMotivo();
            UUID autor = r.getPropuestaPor();
            if (!reclamos.confirmar(dsl, r.getId(), resolucion.name(), yo, ahora)) {
                throw ErroresDeSoporte.sinEsaPropuesta();
            }
            var correlacion = TransaccionDelChat.correlacion(ctx);
            reclamos.publicarResolucion(dsl, reclamos.ver(dsl, r.getId()).orElseThrow(), correlacion);

            conversar.agregar(dsl, t, Lado.SOPORTE, autor, UUID.randomUUID(), texto, null, ahora, correlacion);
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

    /** La lectura de quien no atiende: solo un ticket con reclamo de entrega; si no, no existe para esa persona. */
    public void exigirReclamo(UUID ticketId, ContextoSesion ctx) {
        tx.ejecutar(ctx, dsl -> {
            if (!reclamos.deLosTickets(dsl, List.of(ticketId)).containsKey(ticketId)) {
                throw ErroresDeSoporte.noEncontrado();
            }
            return ticketId;
        });
    }

    public VistaEnAtencion rechazar(UUID ticketId, String motivo, ContextoSesion ctx) {
        UUID yo = ctx.usuarioId();
        String texto = motivo.strip();
        if (texto.isEmpty()) {
            throw ErroresDeSoporte.mensajeVacio("Deja escrito por que rechazas la propuesta.");
        }
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            var t = tickets.ajeno(dsl, ticketId, yo, true).orElseThrow(ErroresDeSoporte::noEncontrado);
            var r = reclamos.bloquearDelTicket(dsl, ticketId).orElseThrow(ErroresDeSoporte::noEncontrado);
            if (!ReclamoDelTicket.abierto(r)) {
                throw ErroresDeSoporte.reclamoTerminado();
            }
            if (!reclamos.retirarPropuesta(dsl, r.getId())) {
                throw ErroresDeSoporte.sinEsaPropuesta();
            }
            avance.registrar(
                    dsl,
                    t,
                    "ESTADO",
                    yo,
                    Map.of("de", t.getEstado(), "a", t.getEstado(), "motivo", "Propuesta rechazada: " + texto),
                    false,
                    ahora,
                    TransaccionDelChat.correlacion(ctx));
            return vistas.enAtencion(dsl, t, yo, ahora);
        });
    }
}
