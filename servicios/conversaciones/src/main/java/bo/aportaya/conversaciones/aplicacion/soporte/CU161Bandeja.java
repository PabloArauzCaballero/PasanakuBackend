package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Pagina;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEvento;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaNota;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaOperador;
import bo.aportaya.conversaciones.dominio.chat.Cursor;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.dominio.soporte.FiltroDeBandeja;
import bo.aportaya.conversaciones.generado.tables.records.EventoTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.NotaTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.conversaciones.infraestructura.soporte.HistorialDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.OperadorRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-161 · lo que el operador lee: bandeja, ficha, notas, historial y companeros. Nada de esto sale hacia la persona.
 * Abrir un ticket deja rastro de lectura; la bandeja no, porque es la lista de trabajo y se relee sola (ADR-075 §5).
 */
@Service
public class CU161Bandeja {

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final HistorialDelTicketRepositorio historial;
    private final OperadorRepositorio operadores;
    private final ArmadoDeTickets vistas;
    private final ParametrosDeSoporte parametros;
    private final RastroDeLecturas rastro;

    public CU161Bandeja(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            HistorialDelTicketRepositorio historial,
            OperadorRepositorio operadores,
            ArmadoDeTickets vistas,
            ParametrosDeSoporte parametros,
            RastroDeLecturas rastro) {
        this.tx = tx;
        this.tickets = tickets;
        this.historial = historial;
        this.operadores = operadores;
        this.vistas = vistas;
        this.parametros = parametros;
        this.rastro = rastro;
    }

    public Pagina<VistaEnAtencion> listar(FiltroDeBandeja filtro, int limite, String cursor, ContextoSesion ctx) {
        // El cursor queda atado a los filtros: el de una bandeja no sirve en otra (regla 96.6.2).
        String clave = "bandeja" + filtro.hashCode();
        Cursor desde = Cursor.leer(cursor, clave);
        UUID operador = ctx.usuarioId();
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            operadores.presente(dsl, operador, ahora);
            var filas = tickets.bandeja(
                    dsl,
                    operador,
                    filtro,
                    ahora,
                    desde == null ? null : desde.instante(),
                    desde == null ? null : desde.id(),
                    limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            String proximo = filas.size() > limite
                    ? new Cursor(
                                    TicketRepositorio.ordenDe(pagina.getLast()),
                                    pagina.getLast().getId())
                            .emitir(clave)
                    : null;
            return new Pagina<>(vistas.enAtencion(dsl, pagina, operador, ahora), proximo);
        });
    }

    public VistaEnAtencion ver(UUID ticketId, String ip, ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            var t = visible(dsl, ticketId, ctx);
            anotarLectura(dsl, t, "ficha del ticket ", 1, ip, ctx);
            return vistas.enAtencion(dsl, t, ctx.usuarioId(), tx.ahora());
        });
    }

    public Pagina<VistaNota> notas(UUID ticketId, int limite, String cursor, String ip, ContextoSesion ctx) {
        String clave = "notas" + ticketId;
        Cursor desde = Cursor.leer(cursor, clave);
        return tx.ejecutar(ctx, dsl -> {
            var t = visible(dsl, ticketId, ctx);
            var filas = historial.notas(
                    dsl,
                    ticketId,
                    desde == null ? null : desde.instante(),
                    desde == null ? null : desde.id(),
                    limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            anotarLectura(dsl, t, "notas del ticket ", pagina.size(), ip, ctx);
            var alias = operadores.alias(
                    dsl, pagina.stream().map(NotaTicketRecord::getAutorId).toList());
            var elementos = pagina.stream()
                    .map(n -> new VistaNota(
                            n.getId(),
                            n.getTexto(),
                            ArmadoDeTickets.operador(n.getAutorId(), alias, ctx.usuarioId()),
                            n.getCreadaEn(),
                            false))
                    .toList();
            String proximo = filas.size() > limite
                    ? new Cursor(
                                    pagina.getLast().getCreadaEn(),
                                    pagina.getLast().getId())
                            .emitir(clave)
                    : null;
            return new Pagina<>(elementos, proximo);
        });
    }

    /** Lo ultimo primero. El cursor lleva la fecha y el id del evento; la version sale de esa fila. */
    public Pagina<VistaEvento> historial(UUID ticketId, int limite, String cursor, String ip, ContextoSesion ctx) {
        String clave = "historial" + ticketId;
        Cursor desde = Cursor.leer(cursor, clave);
        return tx.ejecutar(ctx, dsl -> {
            var t = visible(dsl, ticketId, ctx);
            Long antesDe = desde == null ? null : desde.id().getLeastSignificantBits();
            var filas = historial.historial(dsl, ticketId, antesDe, limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            anotarLectura(dsl, t, "historial del ticket ", pagina.size(), ip, ctx);
            var alias = operadores.alias(dsl, nombrados(pagina));
            var elementos = pagina.stream()
                    .map(e -> evento(e, t.getPersonaId(), alias, ctx.usuarioId()))
                    .toList();
            String proximo = filas.size() > limite
                    ? new Cursor(
                                    pagina.getLast().getOcurridoEn(),
                                    new UUID(0, pagina.getLast().getVersion()))
                            .emitir(clave)
                    : null;
            return new Pagina<>(elementos, proximo);
        });
    }

    /** A quien se le puede pasar un ticket: quien uso la bandeja dentro de la ventana, sin contarme. */
    public List<VistaOperador> companeros(ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            operadores.presente(dsl, ctx.usuarioId(), ahora);
            var ids = operadores.activosDesde(dsl, ahora.minus(parametros.operadorActivo()));
            var alias = operadores.alias(dsl, ids);
            return ids.stream()
                    .map(id -> ArmadoDeTickets.operador(id, alias, ctx.usuarioId()))
                    .toList();
        });
    }

    private TicketAtencionRecord visible(DSLContext dsl, UUID ticketId, ContextoSesion ctx) {
        return tickets.ajeno(dsl, ticketId, ctx.usuarioId(), false).orElseThrow(ErroresDeSoporte::noEncontrado);
    }

    private void anotarLectura(
            DSLContext dsl, TicketAtencionRecord t, String que, int filas, String ip, ContextoSesion ctx) {
        rastro.registrar(dsl, ctx.usuarioId(), t.getPersonaId(), que + t.getId(), filas, ip, tx.ahora());
    }

    /** En una reasignacion {@code de} y {@code a} son operadores: tambien se muestran por su alias. */
    private static VistaEvento evento(EventoTicketRecord e, UUID persona, Map<UUID, String> alias, UUID quien) {
        var d = HistorialDelTicketRepositorio.datos(e);
        boolean personas = "REASIGNADO".equals(e.getTipo());
        boolean porLaPersona = persona.equals(e.getActorId());
        return new VistaEvento(
                e.getVersion(),
                e.getTipo(),
                e.getActorId() == null || porLaPersona ? null : ArmadoDeTickets.operador(e.getActorId(), alias, quien),
                porLaPersona,
                personas ? nombre(d.get("de"), alias, quien) : d.get("de"),
                personas ? nombre(d.get("a"), alias, quien) : d.get("a"),
                d.get("motivo"),
                e.getOcurridoEn());
    }

    private static String nombre(String id, Map<UUID, String> alias, UUID quien) {
        return id == null
                ? null
                : ArmadoDeTickets.operador(UUID.fromString(id), alias, quien).alias();
    }

    private static List<UUID> nombrados(List<EventoTicketRecord> eventos) {
        List<UUID> ids = new ArrayList<>();
        for (var e : eventos) {
            ids.add(e.getActorId());
            if ("REASIGNADO".equals(e.getTipo())) {
                var d = HistorialDelTicketRepositorio.datos(e);
                ids.add(d.get("de") == null ? null : UUID.fromString(d.get("de")));
                ids.add(UUID.fromString(d.get("a")));
            }
        }
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }
}
