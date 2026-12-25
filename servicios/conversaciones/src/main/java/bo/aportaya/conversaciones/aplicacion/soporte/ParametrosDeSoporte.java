package bo.aportaya.conversaciones.aplicacion.soporte;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * El horario, los tiempos y los topes de soporte. TODOS SON VALORES DE PRUEBA: el negocio no los definio (ADR-075,
 * pendiente de Pablo). Si falta uno, el servicio no levanta: un SLA por omision seria una promesa que nadie hizo.
 */
@ConfigurationProperties("aportaya.conversaciones.soporte")
public record ParametrosDeSoporte(
        List<DayOfWeek> dias,
        LocalTime desde,
        LocalTime hasta,
        Map<String, Plazos> sla,
        Map<String, String> prioridadPorCategoria,
        int maxTicketsAbiertos,
        int casosPorDiaConCuentaSuspendida,
        int mensajesPorMinuto,
        int adjuntosPorMinuto,
        Duration cierreAutomatico,
        Duration operadorActivo,
        int maxRespuestasGuardadas) {

    private static final Set<String> PRIORIDADES = Set.of("BAJA", "MEDIA", "ALTA", "URGENTE");
    private static final Set<String> CATEGORIAS =
            Set.of("ACCESO", "SEGURIDAD", "PAGOS", "GRUPO", "BILLETERA", "TIENDA", "CUENTA", "OTRO");

    public record Plazos(Duration primeraRespuesta, Duration resolucion) {}

    public ParametrosDeSoporte {
        exigir(dias != null && !dias.isEmpty() && desde != null && hasta != null, "horario");
        exigir(sla != null && sla.keySet().equals(PRIORIDADES), "sla: una entrada por prioridad");
        exigir(
                prioridadPorCategoria != null
                        && prioridadPorCategoria.keySet().equals(CATEGORIAS)
                        && PRIORIDADES.containsAll(prioridadPorCategoria.values()),
                "prioridad-por-categoria: una prioridad valida por categoria");
        exigir(casosPorDiaConCuentaSuspendida > 0, "casos-por-dia-con-cuenta-suspendida");
        exigir(
                maxTicketsAbiertos > 0 && mensajesPorMinuto > 0 && adjuntosPorMinuto > 0 && maxRespuestasGuardadas > 0,
                "topes mayores a cero");
        exigir(cierreAutomatico != null && operadorActivo != null, "cierre-automatico y operador-activo");
    }

    private static void exigir(boolean cumple, String que) {
        if (!cumple) {
            throw new IllegalStateException("aportaya.conversaciones.soporte: falta o es invalido " + que);
        }
    }
}
