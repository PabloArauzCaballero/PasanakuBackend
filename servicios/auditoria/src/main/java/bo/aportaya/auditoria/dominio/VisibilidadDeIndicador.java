package bo.aportaya.auditoria.dominio;

import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Si un valor se puede mostrar sin que se deduzca lo que hizo una persona (ADR-098). Pura. Se decide una vez, al guardar;
 * ninguna salida decide por su cuenta. Ante la duda, no se muestra.
 */
public final class VisibilidadDeIndicador {

    /** Los nombres son los del contrato ({@code motivoOculto}). */
    public enum MotivoOculto {
        POCAS_PERSONAS,
        IMPORTE_DIARIO,
        TODAVIA_CAMBIA,
        SE_DEDUCE
    }

    /**
     * Lo que informo el servicio dueño.
     *
     * @param personas distintas detras del valor; {@code null} si no las conto
     * @param partesOcultas los dias (o meses) que, segun el dueño, no llegan al minimo
     * @param enPartesOcultas personas distintas de todas esas partes juntas
     * @param esSaldo una foto al cierre: no es la suma de sus dias, es el ultimo
     * @param puedeCambiar el dueño todavia lo recalcula cada noche: quien viera los dos valores restaria la diferencia
     */
    public record Valor(
            PeriodoDeTablero periodo,
            boolean importe,
            int minimo,
            Long personas,
            Set<String> partesOcultas,
            long enPartesOcultas,
            boolean esSaldo,
            boolean puedeCambiar) {}

    /**
     * Lo que ese publico ya puede ver del mismo indicador.
     *
     * @param adentro los dias y meses ya visibles que caen dentro del periodo
     * @param sinDatos los periodos de adentro de los que se sabe que no hubo nada
     * @param contenedorVisible si el mes o el año que contiene a este ya se mostro
     */
    public record YaMostrado(Set<String> adentro, Set<String> sinDatos, boolean contenedorVisible) {}

    private VisibilidadDeIndicador() {}

    public static boolean seMuestra(Publico publico, Valor v, YaMostrado antes) {
        if (v.minimo() <= 0 || (publico == Publico.LIBRO && v.importe())) {
            return true;
        }
        if (motivo(publico, v) != MotivoOculto.SE_DEDUCE || antes.contenedorVisible()) {
            // El total ya salio: mostrar ahora otra parte dejaria mas chico lo que falta, y se deduce restando.
            return false;
        }
        if (antes.adentro().isEmpty()) {
            return true;
        }
        if (v.esSaldo()) {
            // El cierre del mes ES el del ultimo dia: si ese dia quedo oculto, el mes lo contaria.
            return antes.adentro().contains(v.periodo().rango().fin().toString());
        }
        Set<String> faltan = partes(v.periodo());
        faltan.removeAll(antes.adentro());
        faltan.removeAll(antes.sinDatos());
        // Lo que falta se conoce restando. Solo el dueño sabe cuantas personas son, y conto las de SUS partes ocultas:
        // si no
        // son las mismas (un dia que no llego, un mes retenido), el dato no sirve.
        return faltan.isEmpty() || (faltan.equals(v.partesOcultas()) && v.enPartesOcultas() >= v.minimo());
    }

    /** Por que no se muestra algo que quedo oculto. */
    public static MotivoOculto motivo(Publico publico, Valor v) {
        if (publico == Publico.AREAS && v.importe() && v.periodo().codigo().length() == 10) {
            return MotivoOculto.IMPORTE_DIARIO;
        }
        if (v.personas() == null || v.personas() < v.minimo()) {
            return MotivoOculto.POCAS_PERSONAS;
        }
        return publico == Publico.AREAS && v.puedeCambiar() ? MotivoOculto.TODAVIA_CAMBIA : MotivoOculto.SE_DEDUCE;
    }

    private static Set<String> partes(PeriodoDeTablero periodo) {
        LocalDate inicio = periodo.rango().inicio();
        return switch (periodo.codigo().length()) {
            case 4 ->
                IntStream.rangeClosed(1, 12)
                        .mapToObj(mes -> "%s-%02d".formatted(periodo.codigo(), mes))
                        .collect(Collectors.toSet());
            case 7 ->
                inicio.datesUntil(periodo.rango().fin().plusDays(1))
                        .map(LocalDate::toString)
                        .collect(Collectors.toSet());
            default -> new java.util.HashSet<>();
        };
    }
}
