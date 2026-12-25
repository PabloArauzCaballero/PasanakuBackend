package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.EscaleraDeRecordatorios;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos.Obligacion;
import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H1.S4.M3 (D-16) · recordatorios de aporte SIN evento «cuota generada»: un trabajo diario le pregunta a {@code aportes}
 * las obligaciones abiertas cuyo vencimiento cae en la ventana de la escalera ({@code programacion_recordatorio}), y a
 * {@code grupos} quién es el titular y cómo se llama el grupo. Hoy toca un escalón ⇒ un aviso por canal:
 * {@code PREVIO}/{@code VENCIMIENTO} → {@code APORTE_POR_VENCER}; {@code GRACIA}/{@code POST_GRACIA} →
 * {@code APORTE_VENCIDO} (los escalones y su lectura del desfase son los de CU-81).
 *
 * <p><b>Idempotente:</b> la clave de cada aviso es {@code <TIPO>:<obligacion>:<escalón>:<canal>}; correrlo dos veces
 * el mismo día (o en dos réplicas) deja un aviso. Sin escalera cargada no sale nada: no se inventa una por omisión
 * (AP-CU81-02). Las consultas a los dueños van fuera de las transacciones. Contexto: el del sistema, con su traza.
 *
 * <p><b>Degradación declarada:</b> aportes caído o fuera de pacto ⇒ la vuelta se corta sin avisar nada más y la
 * próxima lo reintenta (lo ya avisado no se repite); grupos caído para un grupo ⇒ sus obligaciones quedan para la
 * próxima vuelta y las demás siguen.
 */
@Service
public class RecordatoriosDeAportes {

    public static final String POR_VENCER = "APORTE_POR_VENCER";
    public static final String VENCIDO = "APORTE_VENCIDO";
    static final int PAGINA = 60;

    private static final Logger BITACORA = LoggerFactory.getLogger(RecordatoriosDeAportes.class);
    private static final List<Canal> CANALES = Canal.encendidosPorOmision().stream()
            .sorted(Comparator.comparing(Canal::name))
            .toList();

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final ProgramacionRepositorio programaciones;
    private final CU80DespacharNotificacion cu80;
    private final AportesParaAvisos aportes;
    private final GruposParaAvisos grupos;
    private final TransactionTemplate transaccion;

    public RecordatoriosDeAportes(
            Datos datos,
            NotificacionRepositorio notificaciones,
            ProgramacionRepositorio programaciones,
            CU80DespacharNotificacion cu80,
            AportesParaAvisos aportes,
            GruposParaAvisos grupos,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.programaciones = programaciones;
        this.cu80 = cu80;
        this.aportes = aportes;
        this.grupos = grupos;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    public Resumen ejecutar(LocalDate hoy, ContextoSesion ctx) {
        UUID correlacion = UUID.fromString(ctx.traza().id());
        Optional<int[]> rango = enTransaccion(ctx, programaciones::rango);
        if (rango.isEmpty()) {
            BITACORA.info("recordatorios {}: sin escalera activa; no se avisa", hoy);
            return new Resumen(Estado.SIN_ESCALERA, 0, 0, 0, 0);
        }
        // Un escalón de desfase d cae hoy si vencimiento + d = hoy: vencimiento en [hoy - max, hoy - min].
        LocalDate desde = hoy.minusDays(rango.get()[1]);
        LocalDate hasta = hoy.minusDays(rango.get()[0]);
        Map<UUID, Optional<GruposParaAvisos.Grupo>> grupoDe = new HashMap<>();
        var cuenta = new int[4]; // revisadas, avisadas, sin destinatario, grupo no disponible
        AportesParaAvisos.Cursor cursor = null;
        try {
            do {
                var pagina = aportes.abiertas(desde, hasta, cursor, PAGINA, correlacion);
                for (Obligacion obligacion : pagina.obligaciones()) {
                    cuenta[0]++;
                    Optional<GruposParaAvisos.Grupo> grupo;
                    try {
                        grupo = grupoDe.computeIfAbsent(obligacion.grupoId(), g -> grupos.grupo(g, correlacion));
                    } catch (DuenoNoDisponible caido) {
                        cuenta[3]++;
                        continue;
                    }
                    var titular = grupo.flatMap(g -> g.delParticipante(obligacion.participanteId()));
                    if (titular.isEmpty()) {
                        BITACORA.info("obligacion {}: grupos no da su titular; no se avisa", obligacion.obligacionId());
                        cuenta[2]++;
                        continue;
                    }
                    if (avisar(obligacion, grupo.get().nombre(), titular.get().usuarioId(), hoy, ctx)) {
                        cuenta[1]++;
                    }
                }
                cursor = pagina.siguiente();
            } while (cursor != null);
        } catch (DuenoNoDisponible | RespuestaFueraDeContrato aportesNoContesto) {
            BITACORA.warn("recordatorios {}: vuelta cortada ({})", hoy, aportesNoContesto.getMessage());
            return new Resumen(Estado.CORTADO, cuenta[0], cuenta[1], cuenta[2], cuenta[3]);
        }
        BITACORA.info(
                "recordatorios {}: {} revisadas, {} con aviso, {} sin titular, {} con grupos caido",
                hoy,
                cuenta[0],
                cuenta[1],
                cuenta[2],
                cuenta[3]);
        return new Resumen(Estado.COMPLETO, cuenta[0], cuenta[1], cuenta[2], cuenta[3]);
    }

    /** {@code true} si hoy le toca un escalón; los avisos los deja CU-80 (idempotente por clave). */
    private boolean avisar(Obligacion obligacion, String grupo, UUID usuario, LocalDate hoy, ContextoSesion ctx) {
        return enTransaccion(ctx, dsl -> {
            var desfases =
                    CU81ProgramarRecordatorios.desfasesDe(programaciones.para(dsl, Optional.of(obligacion.grupoId())));
            var escalon = EscaleraDeRecordatorios.escalonDeHoy(
                    EscaleraDeRecordatorios.calcular(obligacion.fechaLimitePago(), desfases), hoy);
            if (escalon.isEmpty()) {
                return false;
            }
            String tipo =
                    switch (escalon.get()) {
                        case PREVIO, VENCIMIENTO -> POR_VENCER;
                        case GRACIA, POST_GRACIA -> VENCIDO;
                    };
            UUID evento = notificaciones
                    .eventoPorTipo(dsl, tipo)
                    .orElseThrow(() -> new IllegalStateException("El catalogo no tiene el evento " + tipo + " activo"));
            List<String> permitidos = notificaciones
                    .evento(dsl, evento)
                    .map(NotificacionRepositorio.Evento::canalesPermitidos)
                    .orElse(List.of());
            var variables = VariablesDelAviso.recordatorioDeAporte(
                    obligacion.saldoPendiente(), obligacion.moneda(), grupo, obligacion.fechaLimitePago());
            // R12-22: un aviso por canal permitido, preparado, y el hecho confirmado una vez: IN_APP (bandeja, D-15) y
            // SOLO el primer externo viable de la `cadena_respaldo`; los demas quedan de respaldo (como
            // AvisosDelCiclo).
            String hecho = tipo + ":" + obligacion.obligacionId() + ":" + escalon.get() + ":";
            for (Canal canal : CANALES) {
                if (permitidos.contains(canal.name())) {
                    cu80.prepararEn(
                            dsl,
                            new EntradaDespacho(
                                    evento,
                                    usuario,
                                    canal.name(),
                                    tipo + "_" + canal.name(),
                                    variables,
                                    false,
                                    hecho + canal.name()),
                            ctx);
                }
            }
            cu80.confirmarEn(dsl, hecho, ctx);
            return true;
        });
    }

    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return transaccion.execute(estado -> datos.conContexto(ctx, trabajo));
    }

    public enum Estado {
        COMPLETO,
        CORTADO,
        SIN_ESCALERA
    }

    public record Resumen(Estado estado, int revisadas, int conAviso, int sinTitular, int conGruposCaido) {}
}
