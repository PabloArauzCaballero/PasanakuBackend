package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Atencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Pagina;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Referencia;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.dominio.chat.Cursor;
import bo.aportaya.conversaciones.dominio.puertos.OperacionesDeLaPersona;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.CodigosDeTicket;
import bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-160 · abrir un ticket, listarlos, ver uno y darlo por terminado. La persona sale del token, nunca del cuerpo; un
 * ticket ajeno es 404 porque la consulta misma filtra por dueno.
 */
@Service
public class CU160PedirAyuda {

    static final String FILTRO = "mis-tickets";

    /** Lo que la persona cuenta. {@code referencia}: la operacion desde la que pidio ayuda, si la hay. */
    public record Pedido(UUID idCliente, String categoria, String asunto, String descripcion, Referencia referencia) {}

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final HiloDelTicketRepositorio hilo;
    private final LimitesDeSoporte limites;
    private final PlazosDelTicket plazos;
    private final AvanceDelTicket avance;
    private final ArmadoDeTickets vistas;
    private final ParametrosDeSoporte parametros;
    private final SoporteConCuentaSuspendida suspension;
    private final OperacionesDeLaPersona operaciones;
    private final CodigosDeTicket codigos;
    private final ReclamoDelTicket reclamo;

    public CU160PedirAyuda(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            HiloDelTicketRepositorio hilo,
            LimitesDeSoporte limites,
            PlazosDelTicket plazos,
            AvanceDelTicket avance,
            ArmadoDeTickets vistas,
            ParametrosDeSoporte parametros,
            SoporteConCuentaSuspendida suspension,
            OperacionesDeLaPersona operaciones,
            CodigosDeTicket codigos,
            ReclamoDelTicket reclamo) {
        this.tx = tx;
        this.tickets = tickets;
        this.hilo = hilo;
        this.limites = limites;
        this.plazos = plazos;
        this.avance = avance;
        this.vistas = vistas;
        this.parametros = parametros;
        this.suspension = suspension;
        this.operaciones = operaciones;
        this.codigos = codigos;
        this.reclamo = reclamo;
    }

    public VistaTicket abrir(Pedido pedido, ContextoSesion ctx) {
        UUID persona = ctx.usuarioId();
        String asunto = pedido.asunto().strip();
        String descripcion = pedido.descripcion().strip();
        if (asunto.isEmpty() || descripcion.isEmpty()) {
            throw ErroresDeSoporte.mensajeVacio("Contanos que paso para poder ayudarte.");
        }
        // Fuera de la transaccion (regla 98.2): la respuesta de otro servicio no puede retener una conexion ni el
        // candado.
        var ref = pedido.referencia();
        boolean verificada = ref != null && operaciones.confirma(ref.tipo(), ref.id(), persona);
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            tickets.serializarAperturas(dsl, persona);
            var previo = tickets.porIdCliente(dsl, persona, pedido.idCliente());
            if (previo.isPresent()) {
                return vistas.paraLaPersona(dsl, previo.get(), true);
            }
            if (tickets.sinCerrar(dsl, persona) >= parametros.maxTicketsAbiertos()) {
                throw ErroresDeSoporte.demasiadosAbiertos();
            }
            suspension.exigirCasoDelDia(dsl, persona, ahora);
            hilo.serializar(dsl, persona);
            if (hilo.porIdCliente(dsl, persona, pedido.idCliente()).isPresent()) {
                throw ErroresDeSoporte.idClienteYaUsado();
            }
            limites.exigirMensaje(dsl, persona, ahora);

            TicketAtencionRecord t = tickets.nuevo(dsl);
            t.setId(UUID.randomUUID());
            t.setCodigo(codigos.libre(dsl));
            t.setPersonaId(persona);
            t.setIdCliente(pedido.idCliente());
            t.setCategoria(pedido.categoria());
            t.setAsunto(asunto);
            t.setPrioridad(parametros.prioridadPorCategoria().get(pedido.categoria()));
            t.setEstado("ABIERTO");
            if (ref != null) {
                t.setReferenciaTipo(ref.tipo());
                t.setReferenciaId(ref.id());
                t.setReferenciaVerificada(verificada);
            }
            t.setUltimaSecuencia(1L);
            t.setUltimaVersion(0L);
            t.setLeidoPersona(1L);
            t.setLeidoSoporte(0L);
            t.setAbiertoEn(ahora);
            t.setUltimoMovimientoEn(ahora);
            suspension.anotar(t);
            plazos.fijar(t, ahora);
            t.store();
            hilo.agregar(dsl, t.getId(), 1L, persona, ArmadoDeTickets.PERSONA, pedido.idCliente(), descripcion, ahora);
            avance.registrar(dsl, t, "ABIERTO", persona, Map.of(), true, ahora, TransaccionDelChat.correlacion(ctx));
            return vistas.paraLaPersona(dsl, t, false);
        });
    }

    public Pagina<VistaTicket> listar(int limite, String cursor, ContextoSesion ctx) {
        Cursor desde = Cursor.leer(cursor, FILTRO);
        return tx.ejecutar(ctx, dsl -> {
            var filas = tickets.deLaPersona(
                    dsl,
                    ctx.usuarioId(),
                    desde == null ? null : desde.instante(),
                    desde == null ? null : desde.id(),
                    limite + 1);
            var pagina = filas.stream().limit(limite).toList();
            String proximo = filas.size() > limite
                    ? new Cursor(
                                    pagina.getLast().getUltimoMovimientoEn(),
                                    pagina.getLast().getId())
                            .emitir(FILTRO)
                    : null;
            return new Pagina<>(vistas.paraLaPersona(dsl, pagina), proximo);
        });
    }

    public VistaTicket ver(UUID ticketId, ContextoSesion ctx) {
        return tx.ejecutar(
                ctx,
                dsl -> vistas.paraLaPersona(
                        dsl,
                        tickets.propio(dsl, ticketId, ctx.usuarioId(), false)
                                .orElseThrow(ErroresDeSoporte::noEncontrado),
                        false));
    }

    /** Cerrar lo ya cerrado no cambia nada ni deja otra fila en el historial. */
    public VistaTicket cerrar(UUID ticketId, ContextoSesion ctx) {
        return tx.ejecutar(ctx, dsl -> {
            var ahora = tx.ahora();
            var t = tickets.propio(dsl, ticketId, ctx.usuarioId(), true).orElseThrow(ErroresDeSoporte::noEncontrado);
            if (!"CERRADO".equals(t.getEstado())) {
                reclamo.exigirTerminado(dsl, ticketId);
                String antes = t.getEstado();
                t.setEstado("CERRADO");
                t.setPausadoDesde(null);
                t.setCerradoEn(ahora);
                avance.registrar(
                        dsl,
                        t,
                        "ESTADO",
                        ctx.usuarioId(),
                        Map.of("de", antes, "a", "CERRADO"),
                        true,
                        ahora,
                        TransaccionDelChat.correlacion(ctx));
            }
            return vistas.paraLaPersona(dsl, t, false);
        });
    }

    public Atencion atencion() {
        return plazos.atencion(tx.ahora());
    }
}
