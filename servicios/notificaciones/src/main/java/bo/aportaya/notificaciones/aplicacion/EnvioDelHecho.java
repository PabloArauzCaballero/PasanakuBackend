package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * El aviso de un hecho a una persona, por los canales que el catalogo permite. Corre en la transaccion de quien llama.
 *
 * <p>R12-22: el mismo camino que {@link AvisosDelCiclo}. Se prepara un aviso por canal permitido y se confirma el HECHO:
 * IN_APP (bandeja, D-15) primero y despues SOLO el primer externo viable de la {@code cadena_respaldo}; los demas quedan en
 * CREADA como respaldo (CU-83 los suprime o los confirma). Un despacho por canal mandaba el mismo hecho por PUSH y por CORREO.
 * Idempotente: preparar dos veces devuelve la misma notificacion y confirmar solo toca las CREADA.
 */
final class EnvioDelHecho {

    private static final List<Canal> CANALES =
            Canal.encendidosPorOmision().stream().sorted().toList();

    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;

    EnvioDelHecho(NotificacionRepositorio notificaciones, CU80DespacharNotificacion cu80) {
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
    }

    /** Cuantos envios quedaron registrados. {@code prefijo} identifica el hecho en la clave de deduplicacion. */
    int registrar(
            DSLContext dsl,
            String tipo,
            UUID usuarioId,
            String prefijo,
            Map<String, String> variables,
            ContextoSesion ctx) {
        UUID evento = notificaciones
                .eventoPorTipo(dsl, tipo)
                .orElseThrow(() -> new IllegalStateException("El catalogo no tiene el evento " + tipo + " activo"));
        List<String> permitidos = notificaciones
                .evento(dsl, evento)
                .map(NotificacionRepositorio.Evento::canalesPermitidos)
                .orElse(List.of());
        for (Canal canal : CANALES) {
            if (permitidos.contains(canal.name())) {
                cu80.prepararEn(
                        dsl,
                        new EntradaDespacho(
                                evento,
                                usuarioId,
                                canal.name(),
                                tipo + "_" + canal.name(),
                                variables,
                                false,
                                prefijo + canal.name()),
                        ctx);
            }
        }
        return (int) cu80.confirmarEn(dsl, prefijo, ctx).stream()
                .filter(s -> s.envioId() != null)
                .count();
    }
}
