package bo.aportaya.conversaciones.chat;

import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.ArmadoDeTickets;
import bo.aportaya.conversaciones.aplicacion.soporte.AvanceDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160CalificarAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda.Pedido;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Atender;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Bandeja;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161RespuestasGuardadas;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162AbrirReclamoDeEntrega;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162ConfirmarReclamoDeEntrega;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega;
import bo.aportaya.conversaciones.aplicacion.soporte.LimitesDeSoporte;
import bo.aportaya.conversaciones.aplicacion.soporte.MantenimientoDeSoporte;
import bo.aportaya.conversaciones.aplicacion.soporte.ParametrosDeSoporte;
import bo.aportaya.conversaciones.aplicacion.soporte.ParametrosDeSoporte.Plazos;
import bo.aportaya.conversaciones.aplicacion.soporte.PlazosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.ReclamoDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.SoporteConCuentaSuspendida;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaMensaje;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte;
import bo.aportaya.conversaciones.dominio.soporte.FiltroDeBandeja;
import bo.aportaya.conversaciones.dominio.soporte.HorarioDeAtencion;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.conversaciones.infraestructura.soporte.CodigosDeTicket;
import bo.aportaya.conversaciones.infraestructura.soporte.EncuestaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.HistorialDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.OperadorRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.ReclamoDeEntregaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.RespuestaGuardadaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** Soporte contra PostgreSQL real, con las piezas de produccion armadas a mano. Datos y plazos SINTETICOS. */
abstract class BaseDeSoporte extends BaseDelChat {

    static final String IP = "203.0.113.7";
    static final FiltroDeBandeja TODO = new FiltroDeBandeja(List.of(), null, null, "TODOS", false);

    /** Doble de los servicios duenos: las operaciones que confirman. */
    final java.util.Set<UUID> suyas = new java.util.HashSet<>();

    CU160PedirAyuda pedir;
    CU160Conversar conversar;
    CU161Atender atender;
    CU161Bandeja bandeja;
    AdjuntosDelTicket fotos;
    CU160CalificarAtencion calificar;
    CU161RespuestasGuardadas guardadas;
    CU162AbrirReclamoDeEntrega reclamar;
    CU162ResolverReclamoDeEntrega resolver;
    CU162ConfirmarReclamoDeEntrega confirmar;
    MantenimientoDeSoporte mantenimiento;
    /** Doble de la sesion: si quien escribe tiene la cuenta suspendida. */
    boolean suspendida;

    final List<DifusionDeSoporte.Novedad> avisos = new CopyOnWriteArrayList<>();

    @BeforeEach
    void armarSoporte() {
        // Lunes 9:00 en La Paz: el horario de prueba esta abierto y las cuentas de plazos son a mano.
        reloj.fijar(java.time.OffsetDateTime.now(ZoneId.of("America/La_Paz"))
                .with(java.time.temporal.TemporalAdjusters.previous(DayOfWeek.MONDAY))
                .withHour(9)
                .truncatedTo(ChronoUnit.HOURS)
                .toInstant());
        var p = parametros();
        var horario = new HorarioDeAtencion(
                Set.copyOf(p.dias()), p.desde(), p.hasta(), ZoneId.of("America/La_Paz"), dia -> false);
        var tickets = new TicketRepositorio();
        var hilo = new HiloDelTicketRepositorio();
        var historial = new HistorialDelTicketRepositorio();
        var operadores = new OperadorRepositorio();
        var reclamos = new ReclamoDeEntregaRepositorio();
        var encuestas = new EncuestaRepositorio();
        var codigos = new CodigosDeTicket(tickets);
        var vistas = new ArmadoDeTickets(tickets, hilo, operadores, reclamos, encuestas);
        calificar = new CU160CalificarAtencion(tx, tickets, encuestas, vistas);
        guardadas = new CU161RespuestasGuardadas(tx, new RespuestaGuardadaRepositorio(), operadores, p);
        var plazos = new PlazosDelTicket(p, horario);
        var limites = new LimitesDeSoporte(hilo, p);
        var reclamo = new ReclamoDelTicket(reclamos, plazos);
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("difusion", (DifusionDeSoporte) avisos::add);
        var avance = new AvanceDelTicket(historial, fabrica.getBeanProvider(DifusionDeSoporte.class));
        suspendida = false;
        var suspension = new SoporteConCuentaSuspendida(() -> suspendida, tickets, p);
        pedir = new CU160PedirAyuda(
                tx,
                tickets,
                hilo,
                limites,
                plazos,
                avance,
                vistas,
                p,
                suspension,
                (tipo, id, quien) -> suyas.contains(id),
                codigos,
                reclamo);
        conversar = new CU160Conversar(
                tx, tickets, hilo, limites, plazos, avance, vistas, new RastroDeLecturas(), suspension, reclamo);
        atender = new CU161Atender(tx, tickets, historial, operadores, conversar, plazos, avance, vistas, p, reclamo);
        reclamar = new CU162AbrirReclamoDeEntrega(tx, tickets, hilo, reclamos, codigos, conversar, avance, p);
        resolver = new CU162ResolverReclamoDeEntrega(tx, tickets, reclamos, miembros, avance, vistas);
        // Doble declarado del segundo factor (regla 65): vale solo "mfa:<quien>:<reclamo>".
        confirmar = new CU162ConfirmarReclamoDeEntrega(
                tx,
                tickets,
                reclamos,
                miembros,
                conversar,
                avance,
                vistas,
                (evidencia, quien, delReclamo, monto, moneda) -> ("mfa:" + quien + ":" + delReclamo).equals(evidencia));
        bandeja = new CU161Bandeja(tx, tickets, historial, operadores, vistas, p, new RastroDeLecturas());
        fotos = new AdjuntosDelTicket(
                tx,
                conversar,
                hilo,
                limites,
                new RastroDeLecturas(),
                AlmacenDeEnsayo.proveedor(almacen),
                10L * 1024 * 1024);
        mantenimiento = new MantenimientoDeSoporte(
                tx, tickets, hilo, avance, p, AlmacenDeEnsayo.proveedor(almacen), Duration.ofHours(24), 50);
    }

    static ParametrosDeSoporte parametros() {
        return new ParametrosDeSoporte(
                List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                LocalTime.of(8, 30),
                LocalTime.of(18, 30),
                Map.of(
                        "URGENTE", new Plazos(Duration.ofMinutes(30), Duration.ofHours(4)),
                        "ALTA", new Plazos(Duration.ofHours(2), Duration.ofHours(8)),
                        "MEDIA", new Plazos(Duration.ofHours(4), Duration.ofHours(20)),
                        "BAJA", new Plazos(Duration.ofHours(10), Duration.ofHours(50))),
                Map.of(
                        "SEGURIDAD",
                        "URGENTE",
                        "ACCESO",
                        "ALTA",
                        "PAGOS",
                        "ALTA",
                        "BILLETERA",
                        "ALTA",
                        "GRUPO",
                        "MEDIA",
                        "TIENDA",
                        "MEDIA",
                        "CUENTA",
                        "MEDIA",
                        "OTRO",
                        "BAJA"),
                3,
                2,
                5,
                2,
                Duration.ofDays(7),
                Duration.ofDays(7),
                4);
    }

    static Pedido pedido() {
        return new Pedido(UUID.randomUUID(), "PAGOS", "No veo mi pago", "Pague ayer y no aparece.", null);
    }

    UUID ticketDe(UUID persona) {
        return pedir.abrir(pedido(), como(persona)).id();
    }

    /** Un ticket de una persona nueva, ya tomado por {@code operador}. */
    UUID tomadoPor(UUID persona, UUID operador) {
        UUID t = ticketDe(persona);
        atender.tomar(t, como(operador));
        return t;
    }

    VistaMensaje escribe(UUID ticket, Lado lado, UUID autor, String texto) {
        return conversar.escribir(ticket, lado, UUID.randomUUID(), texto, null, como(autor));
    }

    /** Un operador que ya uso la bandeja: se le puede reasignar. */
    UUID operadorActivo() {
        UUID o = usuario();
        bandeja.companeros(como(o));
        return o;
    }
}
