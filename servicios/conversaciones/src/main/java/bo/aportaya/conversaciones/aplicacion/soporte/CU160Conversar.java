package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.PaginaDeMensajes;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaMensaje;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.generado.tables.records.MensajeTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-160 y CU-161 · escribir, leer y marcar leido en el hilo, desde los dos lados. El lado lo fija la ruta (segun el
 * permiso que exigio) y decide que ticket se puede tocar: la persona, el suyo; el operador, cualquiera menos el suyo, y
 * para escribir tiene que tenerlo asignado.
 */
@Service
public class CU160Conversar {

    /** Desde que lado se mira el hilo. */
    public enum Lado {
        PERSONA,
        SOPORTE
    }

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final HiloDelTicketRepositorio hilo;
    private final LimitesDeSoporte limites;
    private final PlazosDelTicket plazos;
    private final AvanceDelTicket avance;
    private final ArmadoDeTickets vistas;
    private final RastroDeLecturas rastro;
    private final SoporteConCuentaSuspendida suspension;
    private final ReclamoDelTicket reclamo;

    public CU160Conversar(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            HiloDelTicketRepositorio hilo,
            LimitesDeSoporte limites,
            PlazosDelTicket plazos,
            AvanceDelTicket avance,
            ArmadoDeTickets vistas,
            RastroDeLecturas rastro,
            SoporteConCuentaSuspendida suspension,
            ReclamoDelTicket reclamo) {
        this.tx = tx;
        this.tickets = tickets;
        this.hilo = hilo;
        this.limites = limites;
        this.plazos = plazos;
        this.avance = avance;
        this.vistas = vistas;
        this.rastro = rastro;
        this.suspension = suspension;
        this.reclamo = reclamo;
    }

    public VistaMensaje escribir(
            UUID ticketId, Lado lado, UUID idCliente, String texto, UUID adjuntoId, ContextoSesion ctx) {
        String limpio = texto == null || texto.isBlank() ? null : texto.strip();
        if (limpio == null && adjuntoId == null) {
            throw ErroresDeSoporte.mensajeVacio("Escribi un mensaje o agrega una foto.");
        }
        UUID autor = ctx.usuarioId();
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            var t = exigir(dsl, ticketId, lado, autor, true);
            hilo.serializar(dsl, autor);
            var previo = hilo.porIdCliente(dsl, autor, idCliente);
            if (previo.isPresent()) {
                if (!previo.get().getTicketAtencionId().equals(ticketId)) {
                    throw ErroresDeSoporte.idClienteYaUsado();
                }
                return vistas.mensajes(dsl, List.of(previo.get()), autor, true).getFirst();
            }
            exigirQuePuedaEscribir(t, lado, autor);
            limites.exigirMensaje(dsl, autor, ahora);
            var m = anotar(
                    dsl, t, lado, autor, idCliente, limpio, adjuntoId, ahora, TransaccionDelChat.correlacion(ctx));
            return vistas.mensajes(dsl, List.of(m), autor, false).getFirst();
        });
    }

    /** Lo que la persona contesto por otra pantalla (CU-162), con las mismas consecuencias que escribirlo aca. */
    void escribioLaPersona(
            DSLContext dsl,
            TicketAtencionRecord t,
            UUID idCliente,
            String texto,
            OffsetDateTime ahora,
            UUID correlacion) {
        anotar(dsl, t, Lado.PERSONA, t.getPersonaId(), idCliente, texto, null, ahora, correlacion);
    }

    private MensajeTicketRecord anotar(
            DSLContext dsl,
            TicketAtencionRecord t,
            Lado lado,
            UUID autor,
            UUID idCliente,
            String texto,
            UUID adjuntoId,
            OffsetDateTime ahora,
            UUID correlacion) {
        var m = agregar(dsl, t, lado, autor, idCliente, texto, adjuntoId, ahora, correlacion);
        alEscribir(t, lado, ahora);
        if (lado == Lado.PERSONA) {
            reclamo.contestado(dsl, t, ahora);
        }
        avance.registrar(
                dsl,
                t,
                "MENSAJE",
                autor,
                Map.of("secuencia", String.valueOf(m.getSecuencia())),
                true,
                ahora,
                correlacion);
        return m;
    }

    public PaginaDeMensajes listar(
            UUID ticketId, Lado lado, Long antes, Long despues, int limite, String ip, ContextoSesion ctx) {
        if (antes != null && despues != null) {
            throw new ErroresDelChat.ConsultaInvalida("antesDeSecuencia y despuesDeSecuencia no van juntos.");
        }
        return tx.ejecutar(ctx, dsl -> {
            var t = exigir(dsl, ticketId, lado, ctx.usuarioId(), false);
            var filas = hilo.pagina(dsl, ticketId, antes, despues, limite);
            if (lado == Lado.SOPORTE) {
                rastro.registrar(
                        dsl,
                        ctx.usuarioId(),
                        t.getPersonaId(),
                        "hilo del ticket " + ticketId,
                        filas.size(),
                        ip,
                        tx.ahora());
            }
            // La secuencia no tiene huecos: alcanza con mirar los extremos.
            boolean anteriores = !filas.isEmpty() && filas.getFirst().getSecuencia() > 1;
            long hasta = filas.isEmpty()
                    ? (despues == null ? 0 : despues)
                    : filas.getLast().getSecuencia();
            boolean posteriores = (despues != null || !filas.isEmpty()) && hasta < t.getUltimaSecuencia();
            return new PaginaDeMensajes(vistas.mensajes(dsl, filas, ctx.usuarioId(), false), anteriores, posteriores);
        });
    }

    public void leer(UUID ticketId, Lado lado, long hasta, ContextoSesion ctx) {
        tx.ejecutar(ctx, dsl -> {
            exigir(dsl, ticketId, lado, ctx.usuarioId(), false);
            tickets.leer(dsl, ticketId, lado.name(), hasta);
            if (lado == Lado.PERSONA) {
                tickets.anotarCuenta(dsl, ticketId, suspension.suspendida());
            }
            return null;
        });
    }

    TicketAtencionRecord exigir(DSLContext dsl, UUID ticketId, Lado lado, UUID quien, boolean bloquear) {
        return (lado == Lado.PERSONA
                        ? tickets.propio(dsl, ticketId, quien, bloquear)
                        : tickets.ajeno(dsl, ticketId, quien, bloquear))
                .orElseThrow(ErroresDeSoporte::noEncontrado);
    }

    /** Si lo ultimo del hilo lo dijo soporte: la persona ya tiene algo que contestar. */
    boolean respondido(DSLContext dsl, UUID ticketId) {
        return hilo.ultimoLado(dsl, ticketId)
                .filter(Lado.SOPORTE.name()::equals)
                .isPresent();
    }

    static void exigirQuePuedaEscribir(TicketAtencionRecord t, Lado lado, UUID quien) {
        if ("CERRADO".equals(t.getEstado())) {
            throw ErroresDeSoporte.cerrado();
        }
        if (lado == Lado.SOPORTE && !quien.equals(t.getAsignadoA())) {
            throw ErroresDeSoporte.deOtroOperador();
        }
    }

    /** El mensaje y su foto, con el ticket ya bloqueado: la secuencia no se repite ni deja huecos. */
    MensajeTicketRecord agregar(
            DSLContext dsl,
            TicketAtencionRecord t,
            Lado lado,
            UUID autor,
            UUID idCliente,
            String texto,
            UUID adjuntoId,
            OffsetDateTime ahora,
            UUID correlacion) {
        long secuencia = t.getUltimaSecuencia() + 1;
        var m = hilo.agregar(dsl, t.getId(), secuencia, autor, lado.name(), idCliente, texto, ahora);
        if (adjuntoId != null && !hilo.atar(dsl, adjuntoId, t.getId(), autor, m.getId())) {
            throw ErroresDeSoporte.adjuntoNoDisponible();
        }
        t.setUltimaSecuencia(secuencia);
        if (lado == Lado.SOPORTE) {
            if (t.getPrimeraRespuestaEn() == null) {
                t.setPrimeraRespuestaEn(ahora);
            }
            avance.respondido(dsl, t, correlacion);
        }
        return m;
    }

    /** Si la persona contesta, el ticket que la esperaba vuelve a la cola, y el resuelto se reabre. */
    private void alEscribir(TicketAtencionRecord t, Lado lado, OffsetDateTime ahora) {
        if (lado != Lado.PERSONA) {
            return;
        }
        suspension.anotar(t);
        if ("ESPERANDO_PERSONA".equals(t.getEstado())) {
            t.setEstado("EN_ATENCION");
            plazos.reanudar(t, ahora);
        } else if ("RESUELTO".equals(t.getEstado())) {
            t.setEstado("EN_ATENCION");
            plazos.reabrir(t, ahora);
        }
    }
}
