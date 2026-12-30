package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.generado.tables.records.ReclamoEntregaRecord;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.CodigosDeTicket;
import bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.ReclamoDeEntregaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-162 · lo que entra de publicidad: un negocio reclama una entrega ya congelada, o la entrega se confirmo. El caso
 * vive en un ticket a nombre del CLIENTE, que vence cuando vence su plazo para contestar (lo fija publicidad): la alarma de siempre avisa al
 * equipo. Nada de esto resuelve: eso lo hace una persona ({@link CU162ResolverReclamoDeEntrega}).
 */
@Service
public class CU162AbrirReclamoDeEntrega {

    static final String ASUNTO = "Un negocio dice que ya te entregó tu compra";

    /** El proceso del sistema que abre y cierra estos casos. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000001621");

    private static final String CATEGORIA = "TIENDA";

    private static final String ENTREGADA = "ENTREGADA_CON_CODIGO";

    public record ReclamoNuevo(
            UUID reclamoId,
            UUID compraId,
            UUID socioId,
            UUID clienteId,
            UUID abiertoPor,
            String motivo,
            BigDecimal monto,
            String moneda,
            OffsetDateTime responderHasta) {}

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final ReclamoDeEntregaRepositorio reclamos;
    private final CodigosDeTicket codigos;
    private final HiloDelTicketRepositorio hilo;
    private final CU160Conversar conversar;
    private final AvanceDelTicket avance;
    private final ParametrosDeSoporte parametros;

    public CU162AbrirReclamoDeEntrega(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            HiloDelTicketRepositorio hilo,
            ReclamoDeEntregaRepositorio reclamos,
            CodigosDeTicket codigos,
            CU160Conversar conversar,
            AvanceDelTicket avance,
            ParametrosDeSoporte parametros) {
        this.tx = tx;
        this.tickets = tickets;
        this.reclamos = reclamos;
        this.codigos = codigos;
        this.hilo = hilo;
        this.conversar = conversar;
        this.avance = avance;
        this.parametros = parametros;
    }

    /** @return si abrio uno; false si ese reclamo ya estaba */
    public boolean abrir(ReclamoNuevo nuevo, Traza traza) {
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        return tx.ejecutar(ctx, dsl -> {
            tickets.serializarAperturas(dsl, nuevo.clienteId());
            if (reclamos.ver(dsl, nuevo.reclamoId()).isPresent()) {
                return false;
            }
            var ahora = tx.ahora();
            var t = ticket(dsl, nuevo, ahora);
            t.store();
            reclamo(dsl, nuevo, t.getId(), ahora).store();
            var correlacion = TransaccionDelChat.correlacion(ctx);
            avance.registrar(dsl, t, "ABIERTO", null, Map.of(), true, ahora, correlacion);
            avance.reclamado(dsl, t, correlacion);
            return true;
        });
    }

    /** El cliente contesto desde su compra: entra al hilo como un mensaje suyo, una vez. */
    public boolean contestar(UUID reclamoId, String texto, Traza traza) {
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        return tx.ejecutar(ctx, dsl -> {
            var t = delReclamo(dsl, reclamoId);
            var r = reclamos.bloquearDelTicket(dsl, t.getId()).orElseThrow();
            UUID idCliente = UUID.nameUUIDFromBytes(("respuesta:" + reclamoId).getBytes(StandardCharsets.UTF_8));
            if (!ReclamoDelTicket.abierto(r)
                    || hilo.porIdCliente(dsl, r.getClienteId(), idCliente).isPresent()) {
                return false;
            }
            conversar.escribioLaPersona(dsl, t, idCliente, texto, tx.ahora(), TransaccionDelChat.correlacion(ctx));
            return true;
        });
    }

    /**
     * La entrega se confirmo con el codigo. {@code publicidad} solo avisa esto si el codigo llego ANTES que cualquier
     * decision, y ahi una resolucion posterior nunca se ejecuta: si soporte ya habia resuelto, se corrige para que el
     * ticket diga lo mismo que la plata. Lo resuelto queda en el historial y en la propuesta.
     */
    public boolean cerrar(UUID reclamoId, String causa, Traza traza) {
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        return tx.ejecutar(ctx, dsl -> {
            var t = delReclamo(dsl, reclamoId);
            var r = reclamos.bloquearDelTicket(dsl, t.getId()).orElseThrow();
            boolean resueltoSinEjecutar = "RESUELTO".equals(r.getEstado()) && ENTREGADA.equals(causa);
            if (!ReclamoDelTicket.abierto(r) && !resueltoSinEjecutar) {
                return false;
            }
            var ahora = tx.ahora();
            r.setEstado("CERRADO");
            r.setCausaCierre(causa);
            r.setCerradoEn(ahora);
            r.setResolucion(null);
            r.setMotivoResolucion(null);
            r.setResueltoPor(null);
            r.setResueltoEn(null);
            r.store();
            String antes = t.getEstado();
            // Un ticket que la persona reabrio o que ya se cerro solo no cambia de estado: queda el rastro del cierre.
            boolean cierraElTicket = !resueltoSinEjecutar || "RESUELTO".equals(antes);
            String despues = cierraElTicket ? "CERRADO" : antes;
            if (cierraElTicket) {
                t.setEstado(despues);
                t.setPausadoDesde(null);
                t.setCerradoEn(ahora);
            }
            avance.registrar(
                    dsl,
                    t,
                    "ESTADO",
                    null,
                    Map.of("de", antes, "a", despues, "motivo", causa),
                    true,
                    ahora,
                    TransaccionDelChat.correlacion(ctx));
            return true;
        });
    }

    /** Los eventos viajan por temas distintos: este puede llegar antes que la apertura. Se reintenta y, si no, a la .DLT. */
    private TicketAtencionRecord delReclamo(DSLContext dsl, UUID reclamoId) {
        UUID ticket = reclamos.ver(dsl, reclamoId)
                .orElseThrow(() -> new IllegalStateException("todavia no llego la apertura del reclamo " + reclamoId))
                .getTicketAtencionId();
        return tickets.bloquear(dsl, ticket).orElseThrow();
    }

    private TicketAtencionRecord ticket(DSLContext dsl, ReclamoNuevo nuevo, OffsetDateTime ahora) {
        var t = tickets.nuevo(dsl);
        t.setId(UUID.randomUUID());
        t.setCodigo(codigos.libre(dsl));
        t.setPersonaId(nuevo.clienteId());
        t.setIdCliente(nuevo.reclamoId());
        t.setCategoria(CATEGORIA);
        t.setAsunto(ASUNTO);
        t.setPrioridad(parametros.prioridadPorCategoria().get(CATEGORIA));
        t.setEstado("ABIERTO");
        t.setReferenciaTipo("COMPRA");
        t.setReferenciaId(nuevo.compraId());
        t.setReferenciaVerificada(true);
        // El hilo nace vacio: lo que dijo el negocio va en el reclamo, no en un mensaje que nadie escribio.
        t.setUltimaSecuencia(0L);
        t.setUltimaVersion(0L);
        t.setLeidoPersona(0L);
        t.setLeidoSoporte(0L);
        t.setAbiertoEn(ahora);
        t.setUltimoMovimientoEn(ahora);
        t.setVencePrimeraRespuestaEn(nuevo.responderHasta());
        t.setVenceResolucionEn(nuevo.responderHasta());
        return t;
    }

    private ReclamoEntregaRecord reclamo(DSLContext dsl, ReclamoNuevo nuevo, UUID ticket, OffsetDateTime ahora) {
        var r = reclamos.nuevo(dsl);
        r.setId(nuevo.reclamoId());
        r.setTicketAtencionId(ticket);
        r.setCompraId(nuevo.compraId());
        r.setSocioComercialId(nuevo.socioId());
        r.setClienteId(nuevo.clienteId());
        r.setAbiertoPor(nuevo.abiertoPor());
        r.setMotivo(nuevo.motivo());
        r.setMonto(nuevo.monto());
        r.setMoneda(nuevo.moneda());
        r.setEstado(ReclamoDelTicket.ESPERANDO_CLIENTE);
        r.setVenceRespuestaEn(nuevo.responderHasta());
        r.setAbiertoEn(ahora);
        return r;
    }
}
