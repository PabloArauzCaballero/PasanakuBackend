package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaNota;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaOperador;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.dominio.soporte.EstadoDeTicket;
import bo.aportaya.conversaciones.generado.tables.records.NotaTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.HistorialDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.OperadorRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-161 · lo que el operador decide sobre un ticket. Cada acto corre con la fila bloqueada (dos operadores que toman
 * el mismo ticket se serializan y pierde el segundo) y deja su fila en el historial. Repetir un acto ya hecho no lo
 * repite.
 */
@Service
public class CU161Atender {

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final HistorialDelTicketRepositorio historial;
    private final OperadorRepositorio operadores;
    private final CU160Conversar conversar;
    private final PlazosDelTicket plazos;
    private final AvanceDelTicket avance;
    private final ArmadoDeTickets vistas;
    private final ParametrosDeSoporte parametros;
    private final ReclamoDelTicket reclamo;

    public CU161Atender(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            HistorialDelTicketRepositorio historial,
            OperadorRepositorio operadores,
            CU160Conversar conversar,
            PlazosDelTicket plazos,
            AvanceDelTicket avance,
            ArmadoDeTickets vistas,
            ParametrosDeSoporte parametros,
            ReclamoDelTicket reclamo) {
        this.tx = tx;
        this.tickets = tickets;
        this.historial = historial;
        this.operadores = operadores;
        this.conversar = conversar;
        this.plazos = plazos;
        this.avance = avance;
        this.vistas = vistas;
        this.parametros = parametros;
        this.reclamo = reclamo;
    }

    public VistaEnAtencion tomar(UUID ticketId, ContextoSesion ctx) {
        UUID yo = ctx.usuarioId();
        return conElTicket(ticketId, ctx, (dsl, t) -> {
            if (yo.equals(t.getAsignadoA())) {
                return;
            }
            if (t.getAsignadoA() != null) {
                throw ErroresDeSoporte.yaTomado();
            }
            if (estado(t) != EstadoDeTicket.ABIERTO) {
                throw ErroresDeSoporte.transicionNoAdmitida();
            }
            operadores.presente(dsl, yo, tx.ahora());
            t.setAsignadoA(yo);
            t.setEstado(EstadoDeTicket.EN_ATENCION.name());
            registrar(dsl, t, "TOMADO", Map.of(), true, ctx);
        });
    }

    public VistaEnAtencion reasignar(UUID ticketId, UUID destino, String motivo, ContextoSesion ctx) {
        return conElTicket(ticketId, ctx, (dsl, t) -> {
            if (destino.equals(t.getAsignadoA())) {
                return;
            }
            if (estado(t) == EstadoDeTicket.CERRADO) {
                throw ErroresDeSoporte.transicionNoAdmitida();
            }
            var desde = tx.ahora().minus(parametros.operadorActivo());
            if (destino.equals(t.getPersonaId()) || !operadores.activo(dsl, destino, desde)) {
                throw ErroresDeSoporte.operadorNoDisponible();
            }
            Map<String, String> datos = t.getAsignadoA() == null
                    ? Map.of("a", destino.toString(), "motivo", motivo.strip())
                    : Map.of("de", t.getAsignadoA().toString(), "a", destino.toString(), "motivo", motivo.strip());
            boolean cambiaParaLaPersona = estado(t) == EstadoDeTicket.ABIERTO;
            t.setAsignadoA(destino);
            if (cambiaParaLaPersona) {
                t.setEstado(EstadoDeTicket.EN_ATENCION.name());
            }
            registrar(dsl, t, "REASIGNADO", datos, cambiaParaLaPersona, ctx);
        });
    }

    /** Subir la prioridad no regala tiempo, y ningun cambio borra lo que el plazo estuvo en pausa. */
    public VistaEnAtencion priorizar(UUID ticketId, String prioridad, String motivo, ContextoSesion ctx) {
        return conElTicket(ticketId, ctx, (dsl, t) -> {
            if (prioridad.equals(t.getPrioridad())) {
                return;
            }
            if (!estado(t).conPlazoVivo()) {
                throw ErroresDeSoporte.transicionNoAdmitida();
            }
            var datos = Map.of("de", t.getPrioridad(), "a", prioridad, "motivo", motivo.strip());
            plazos.cambiarPrioridad(t, prioridad);
            registrar(dsl, t, "PRIORIDAD", datos, false, ctx);
        });
    }

    public VistaEnAtencion cambiarEstado(UUID ticketId, String a, String mensaje, ContextoSesion ctx) {
        EstadoDeTicket destino = EstadoDeTicket.valueOf(a);
        String texto = mensaje == null || mensaje.isBlank() ? null : mensaje.strip();
        return conElTicket(ticketId, ctx, (dsl, t) -> {
            EstadoDeTicket antes = estado(t);
            if (antes == destino) {
                return;
            }
            if (!antes.admite(destino)) {
                throw ErroresDeSoporte.transicionNoAdmitida();
            }
            if (!ctx.usuarioId().equals(t.getAsignadoA())) {
                throw ErroresDeSoporte.deOtroOperador();
            }
            if (destino != EstadoDeTicket.EN_ATENCION) {
                reclamo.exigirTerminado(dsl, ticketId);
            }
            if (destino == EstadoDeTicket.RESUELTO && texto == null) {
                throw ErroresDeSoporte.mensajeVacio("Contale a la persona como se resolvio.");
            }
            if (destino == EstadoDeTicket.ESPERANDO_PERSONA && texto == null && !conversar.respondido(dsl, ticketId)) {
                // Sin una respuesta, pausar el plazo solo esconderia el ticket: la persona no sabe que la esperan.
                throw ErroresDeSoporte.mensajeVacio("Contale a la persona que necesitas de ella.");
            }
            var ahora = tx.ahora();
            if (texto != null) {
                conversar.agregar(
                        dsl,
                        t,
                        Lado.SOPORTE,
                        ctx.usuarioId(),
                        UUID.randomUUID(),
                        texto,
                        null,
                        ahora,
                        TransaccionDelChat.correlacion(ctx));
            }
            aplicar(t, antes, destino, ahora);
            registrar(dsl, t, "ESTADO", Map.of("de", antes.name(), "a", destino.name()), true, ctx);
        });
    }

    public VistaNota anotar(UUID ticketId, UUID idCliente, String texto, ContextoSesion ctx) {
        if (texto.isBlank()) {
            throw ErroresDeSoporte.mensajeVacio("Escribi la nota.");
        }
        UUID yo = ctx.usuarioId();
        return tx.ejecutar(ctx, dsl -> {
            var t = tickets.ajeno(dsl, ticketId, yo, true).orElseThrow(ErroresDeSoporte::noEncontrado);
            var previa = historial.notaPorIdCliente(dsl, yo, idCliente);
            if (previa.isPresent()) {
                if (!previa.get().getTicketAtencionId().equals(ticketId)) {
                    throw ErroresDeSoporte.idClienteYaUsado();
                }
                return nota(dsl, previa.get(), true);
            }
            var n = historial.anotar(dsl, ticketId, yo, idCliente, texto.strip(), tx.ahora());
            registrar(dsl, t, "NOTA", Map.of(), false, ctx);
            return nota(dsl, n, false);
        });
    }

    public VistaOperador presentarse(String alias, ContextoSesion ctx) {
        String limpio = alias.strip();
        return tx.ejecutar(ctx, dsl -> {
            operadores.presente(dsl, ctx.usuarioId(), tx.ahora());
            operadores.nombrar(dsl, ctx.usuarioId(), limpio.isEmpty() ? null : limpio);
            return ArmadoDeTickets.operador(
                    ctx.usuarioId(), operadores.alias(dsl, List.of(ctx.usuarioId())), ctx.usuarioId());
        });
    }

    private void aplicar(TicketAtencionRecord t, EstadoDeTicket antes, EstadoDeTicket destino, OffsetDateTime ahora) {
        t.setEstado(destino.name());
        switch (destino) {
            case ESPERANDO_PERSONA -> plazos.pausar(t, ahora);
            case EN_ATENCION -> {
                if (antes == EstadoDeTicket.RESUELTO) {
                    plazos.reabrir(t, ahora);
                } else {
                    plazos.reanudar(t, ahora);
                }
            }
            case RESUELTO -> {
                t.setPausadoDesde(null);
                t.setResueltoEn(ahora);
            }
            case CERRADO -> t.setCerradoEn(ahora);
            case ABIERTO -> throw ErroresDeSoporte.transicionNoAdmitida();
        }
    }

    private VistaEnAtencion conElTicket(
            UUID ticketId, ContextoSesion ctx, BiConsumer<DSLContext, TicketAtencionRecord> acto) {
        return tx.ejecutar(ctx, dsl -> {
            var t = tickets.ajeno(dsl, ticketId, ctx.usuarioId(), true).orElseThrow(ErroresDeSoporte::noEncontrado);
            acto.accept(dsl, t);
            return vistas.enAtencion(dsl, t, ctx.usuarioId(), tx.ahora());
        });
    }

    private void registrar(
            DSLContext dsl,
            TicketAtencionRecord t,
            String tipo,
            Map<String, String> datos,
            boolean visible,
            ContextoSesion ctx) {
        avance.registrar(
                dsl, t, tipo, ctx.usuarioId(), datos, visible, tx.ahora(), TransaccionDelChat.correlacion(ctx));
    }

    private VistaNota nota(DSLContext dsl, NotaTicketRecord n, boolean repetida) {
        var alias = operadores.alias(dsl, List.of(n.getAutorId()));
        return new VistaNota(
                n.getId(),
                n.getTexto(),
                ArmadoDeTickets.operador(n.getAutorId(), alias, n.getAutorId()),
                n.getCreadaEn(),
                repetida);
    }

    private static EstadoDeTicket estado(TicketAtencionRecord t) {
        return EstadoDeTicket.valueOf(t.getEstado());
    }
}
