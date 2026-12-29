package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Referencia;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaAdjunto;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEncuesta;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaMensaje;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaOperador;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaPropuesta;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaReclamo;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.generado.tables.records.AdjuntoTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.EncuestaTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.MensajeTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.ReclamoEntregaRecord;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.EncuestaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.OperadorRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.ReclamoDeEntregaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** De filas a vistas, por pagina y no de a una. */
@Component
public class ArmadoDeTickets {

    static final String PERSONA = "PERSONA";
    static final String SOPORTE = "SOPORTE";

    private final TicketRepositorio tickets;
    private final HiloDelTicketRepositorio hilo;
    private final OperadorRepositorio operadores;
    private final ReclamoDeEntregaRepositorio reclamos;
    private final EncuestaRepositorio encuestas;

    public ArmadoDeTickets(
            TicketRepositorio tickets,
            HiloDelTicketRepositorio hilo,
            OperadorRepositorio operadores,
            ReclamoDeEntregaRepositorio reclamos,
            EncuestaRepositorio encuestas) {
        this.tickets = tickets;
        this.hilo = hilo;
        this.operadores = operadores;
        this.reclamos = reclamos;
        this.encuestas = encuestas;
    }

    public List<VistaTicket> paraLaPersona(DSLContext dsl, List<TicketAtencionRecord> filas) {
        var noLeidos = tickets.noLeidos(dsl, ids(filas), PERSONA);
        var suyos = reclamos.deLosTickets(dsl, ids(filas));
        var notas = encuestas.deLosTickets(dsl, ids(filas));
        return filas.stream()
                .map(t -> comun(
                        t, noLeidos.getOrDefault(t.getId(), 0), false, suyos.get(t.getId()), notas.get(t.getId())))
                .toList();
    }

    public VistaTicket paraLaPersona(DSLContext dsl, TicketAtencionRecord t, boolean repetido) {
        var id = List.of(t.getId());
        return comun(
                t,
                tickets.noLeidos(dsl, id, PERSONA).getOrDefault(t.getId(), 0),
                repetido,
                reclamos.deLosTickets(dsl, id).get(t.getId()),
                encuestas.deLosTickets(dsl, id).get(t.getId()));
    }

    public List<VistaEnAtencion> enAtencion(
            DSLContext dsl, List<TicketAtencionRecord> filas, UUID operador, OffsetDateTime ahora) {
        var noLeidos = tickets.noLeidos(dsl, ids(filas), SOPORTE);
        var suyos = reclamos.deLosTickets(dsl, ids(filas));
        var notas = encuestas.deLosTickets(dsl, ids(filas));
        var alias = operadores.alias(
                dsl,
                filas.stream()
                        .map(TicketAtencionRecord::getAsignadoA)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList());
        return filas.stream()
                .map(t -> new VistaEnAtencion(
                        comun(
                                t,
                                noLeidos.getOrDefault(t.getId(), 0),
                                false,
                                suyos.get(t.getId()),
                                notas.get(t.getId())),
                        t.getPersonaId(),
                        t.getPrioridad(),
                        t.getAsignadoA() == null ? null : operador(t.getAsignadoA(), alias, operador),
                        t.getUltimaVersion(),
                        t.getVencePrimeraRespuestaEn(),
                        t.getPrimeraRespuestaEn(),
                        t.getVenceResolucionEn(),
                        t.getProximoVencimientoEn(),
                        t.getProximoVencimientoEn() != null
                                && t.getProximoVencimientoEn().isBefore(ahora),
                        t.getCuentaSuspendida(),
                        t.getReferenciaTipo() == null ? null : Boolean.TRUE.equals(t.getReferenciaVerificada()),
                        propuesta(suyos.get(t.getId()), operador)))
                .toList();
    }

    private static VistaPropuesta propuesta(ReclamoEntregaRecord r, UUID operador) {
        return r == null || r.getPropuestaPor() == null || !ReclamoDelTicket.abierto(r)
                ? null
                : new VistaPropuesta(
                        r.getPropuestaResolucion(),
                        r.getPropuestaMotivo(),
                        r.getPropuestaPor().equals(operador),
                        r.getPropuestaEn());
    }

    public VistaEnAtencion enAtencion(DSLContext dsl, TicketAtencionRecord t, UUID operador, OffsetDateTime ahora) {
        return enAtencion(dsl, List.of(t), operador, ahora).getFirst();
    }

    public List<VistaMensaje> mensajes(DSLContext dsl, List<MensajeTicketRecord> filas, UUID quien, boolean repetido) {
        var adjuntos = hilo.adjuntosDe(
                dsl, filas.stream().map(MensajeTicketRecord::getId).toList());
        return filas.stream()
                .map(m -> {
                    boolean mio = m.getAutorId().equals(quien);
                    return new VistaMensaje(
                            m.getId(),
                            m.getTicketAtencionId(),
                            m.getSecuencia(),
                            m.getLado(),
                            mio,
                            mio ? m.getIdCliente() : null,
                            m.getTexto(),
                            adjunto(adjuntos.get(m.getId())),
                            m.getEnviadoEn(),
                            repetido);
                })
                .toList();
    }

    static VistaAdjunto adjunto(AdjuntoTicketRecord a) {
        return a == null ? null : new VistaAdjunto(a.getId(), a.getTipoDetectado(), a.getBytes());
    }

    /** Sin alias propio, los primeros cuatro caracteres de su id: alcanza para distinguir y no nombra a nadie. */
    static VistaOperador operador(UUID id, Map<UUID, String> alias, UUID quienMira) {
        String corto = "Operador " + id.toString().substring(0, 4).toUpperCase(Locale.ROOT);
        return new VistaOperador(id, alias.getOrDefault(id, corto), id.equals(quienMira));
    }

    private static List<UUID> ids(List<TicketAtencionRecord> filas) {
        return filas.stream().map(TicketAtencionRecord::getId).toList();
    }

    private static VistaTicket comun(
            TicketAtencionRecord t, long noLeidos, boolean repetido, ReclamoEntregaRecord r, EncuestaTicketRecord e) {
        return new VistaTicket(
                t.getId(),
                t.getCodigo(),
                t.getCategoria(),
                t.getAsunto(),
                t.getEstado(),
                t.getReferenciaTipo() == null ? null : new Referencia(t.getReferenciaTipo(), t.getReferenciaId()),
                t.getUltimaSecuencia(),
                noLeidos,
                t.getAbiertoEn(),
                t.getUltimoMovimientoEn(),
                t.getResueltoEn(),
                t.getCerradoEn(),
                repetido,
                r == null ? null : reclamo(r),
                e == null ? null : new VistaEncuesta(e.getPuntaje(), e.getComentario(), e.getCreadaEn()),
                e == null && calificable(t));
    }

    /** Cerrado y contestado por soporte: a quien nadie atendio no se le pregunta como lo atendieron. */
    static boolean calificable(TicketAtencionRecord t) {
        return "CERRADO".equals(t.getEstado()) && t.getPrimeraRespuestaEn() != null;
    }

    private static VistaReclamo reclamo(ReclamoEntregaRecord r) {
        return new VistaReclamo(
                r.getId(),
                r.getSocioComercialId(),
                r.getMotivo(),
                r.getMonto().toPlainString(),
                r.getMoneda(),
                r.getEstado(),
                r.getVenceRespuestaEn(),
                r.getRespondidoEn(),
                r.getResolucion(),
                r.getResueltoEn() == null ? r.getCerradoEn() : r.getResueltoEn());
    }
}
