package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/** Un aviso por cada canal que permite el catalogo; CU-80 deja la bandeja y manda por el primer externo que se pueda. */
final class AvisoPorTodosSusCanales {

    /** Salen por fuera aunque lleguen tarde: enterarse tarde de un acceso ajeno o de un plazo para defenderse sigue sirviendo. */
    private static final Set<String> SALEN_SIEMPRE = Set.of("SEGURIDAD", "REGULATORIA");

    /** Siguen siendo ciertos y piden algo a la persona aunque lleguen dias despues: que su cuota no se paga sola, o que tiene que corregir su cuenta. */
    private static final Set<String> VALEN_AUNQUE_TARDEN = Set.of("PAGO_AUTOMATICO_APAGADO", "ENTREGA_DEVUELTA");

    /** Los canales encendidos por omision, en orden estable. */
    private static final List<Canal> CANALES = Canal.encendidosPorOmision().stream()
            .sorted(Comparator.comparing(Canal::name))
            .toList();

    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;

    AvisoPorTodosSusCanales(NotificacionRepositorio notificaciones, CU80DespacharNotificacion cu80) {
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
    }

    /** La clave del hecho para esa persona: con ella el mismo hecho no se avisa dos veces. */
    static String claveDelHecho(String tipo, UUID agregado, UUID usuarioId) {
        return tipo + ":" + agregado + ":" + usuarioId + ":";
    }

    void despachar(DSLContext dsl, UUID agregado, Aviso aviso, boolean viejo, ContextoSesion ctx) {
        despachar(dsl, claveDelHecho(aviso.clave(), agregado, aviso.usuarioId()), aviso, viejo, ctx);
    }

    /** Con la clave dada: para volver a avisar un hecho del que ya se aviso, con otra fecha. */
    void despachar(DSLContext dsl, String hecho, Aviso aviso, boolean viejo, ContextoSesion ctx) {
        UUID evento = notificaciones
                .eventoPorTipo(dsl, aviso.tipo())
                .orElseThrow(() -> new IllegalStateException(
                        "El catalogo no tiene el evento notificable " + aviso.tipo() + " activo"));
        var politica = notificaciones.evento(dsl, evento).orElseThrow();
        List<String> permitidos =
                viejo && !SALEN_SIEMPRE.contains(politica.categoria()) && !VALEN_AUNQUE_TARDEN.contains(aviso.tipo())
                        ? List.of(Canal.IN_APP.name())
                        : politica.canalesPermitidos();
        for (Canal canal : CANALES) {
            if (permitidos.contains(canal.name())) {
                cu80.prepararEn(
                        dsl,
                        new EntradaDespacho(
                                evento,
                                aviso.usuarioId(),
                                canal.name(),
                                aviso.tipo() + "_" + canal.name(),
                                aviso.variables(),
                                false,
                                hecho + canal.name()),
                        ctx);
            }
        }
        cu80.confirmarEn(dsl, hecho, ctx);
    }
}
