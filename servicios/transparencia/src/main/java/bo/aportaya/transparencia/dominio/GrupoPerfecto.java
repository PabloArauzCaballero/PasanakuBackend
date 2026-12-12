package bo.aportaya.transparencia.dominio;

import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * H3.S7.M3 · El logro de grupo «Grupo perfecto»: el ciclo termino con todas las personas puntuales en todos sus
 * periodos (el fondo se devuelve antes y suben todos).
 *
 * <p>Se otorga <b>una vez por ciclo</b>: la clave {@link #claveDeIdempotencia} es determinista por grupo y ciclo, y es
 * lo que la persistencia usa como unicidad (regla 91.1.4) para que un reintento del evento de cierre no lo otorgue
 * dos veces. Con un atraso en proceso no se otorga todavia (no se sabe aun); con un atraso firme, nunca en ese ciclo.
 */
public final class GrupoPerfecto {

    public enum Veredicto {
        OTORGAR,
        PENDIENTE_DE_EXPEDIENTES,
        NO_CORRESPONDE
    }

    private GrupoPerfecto() {}

    public static String claveDeIdempotencia(UUID grupoId, int ciclo) {
        return "GRUPO_PERFECTO:" + grupoId + ":" + ciclo;
    }

    /**
     * @param periodosPorPersona los periodos del ciclo de cada participante; el ciclo debe estar cerrado
     * @param minimoDeParticipantes cuantas personas hacen falta para que haya «grupo»: llega como dato (parametro),
     *     no como constante (invariante 10)
     */
    public static Veredicto evaluar(
            boolean cicloCerrado, Map<UUID, List<Periodo>> periodosPorPersona, int minimoDeParticipantes) {
        if (!cicloCerrado
                || periodosPorPersona.size() < minimoDeParticipantes
                || periodosPorPersona.values().stream().anyMatch(List::isEmpty)) {
            return Veredicto.NO_CORRESPONDE;
        }
        Collection<List<Periodo>> todos = periodosPorPersona.values();
        if (todos.stream().anyMatch(ps -> ps.contains(Periodo.ATRASO_FIRME))) {
            return Veredicto.NO_CORRESPONDE;
        }
        if (todos.stream().anyMatch(ps -> ps.contains(Periodo.ATRASO_EN_PROCESO))) {
            return Veredicto.PENDIENTE_DE_EXPEDIENTES;
        }
        return Veredicto.OTORGAR;
    }
}
