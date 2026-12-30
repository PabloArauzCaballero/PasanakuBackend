package bo.aportaya.erp.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Propone a que corresponde cada linea del banco: mismo sentido, mismo importe y fecha cercana. Primero mira el mayor; si
 * no hay nada, los pagos y cobros del ERP. Solo propone: no asienta, no paga y no guarda nada.
 */
public final class CruceDeBanco {

    public record Candidato(
            String origen, UUID id, LocalDate fecha, String sentido, BigDecimal monto, String referencia) {}

    public record Propuesta(Candidato candidato, boolean coincideReferencia) {}

    /** UNA (un solo candidato y nadie mas lo reclama), AMBIGUA o NINGUNA. */
    public record Cruzada(ExtractoDeBanco.Linea linea, String situacion, List<Propuesta> propuestas) {}

    public record Resultado(List<Cruzada> lineas, List<Candidato> delMayorSinLinea) {}

    public static Resultado cruzar(
            List<ExtractoDeBanco.Linea> lineas,
            List<Candidato> mayor,
            List<Candidato> documentos,
            int diasDeTolerancia) {
        List<List<Candidato>> por = new ArrayList<>();
        Map<UUID, Integer> reclamos = new HashMap<>();
        for (var linea : lineas) {
            var hallados = parecidos(linea, mayor, diasDeTolerancia);
            if (hallados.isEmpty()) {
                hallados = parecidos(linea, documentos, diasDeTolerancia);
            }
            hallados.forEach(c -> reclamos.merge(c.id(), 1, Integer::sum));
            por.add(hallados);
        }
        List<Cruzada> cruzadas = new ArrayList<>();
        for (int i = 0; i < lineas.size(); i++) {
            var linea = lineas.get(i);
            var hallados = por.get(i);
            var situacion = hallados.isEmpty()
                    ? "NINGUNA"
                    : hallados.size() == 1 && reclamos.get(hallados.get(0).id()) == 1 ? "UNA" : "AMBIGUA";
            cruzadas.add(new Cruzada(
                    linea,
                    situacion,
                    hallados.stream()
                            .map(c -> new Propuesta(
                                    c,
                                    linea.referencia() != null
                                            && linea.referencia().equalsIgnoreCase(c.referencia())))
                            .limit(10)
                            .toList()));
        }
        return new Resultado(
                cruzadas,
                mayor.stream().filter(c -> !reclamos.containsKey(c.id())).toList());
    }

    private static List<Candidato> parecidos(ExtractoDeBanco.Linea linea, List<Candidato> candidatos, int dias) {
        return candidatos.stream()
                .filter(c -> c.sentido().equals(linea.sentido())
                        && c.monto().compareTo(linea.monto()) == 0
                        && Math.abs(ChronoUnit.DAYS.between(linea.fecha(), c.fecha())) <= dias)
                .toList();
    }

    private CruceDeBanco() {}
}
