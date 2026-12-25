package bo.aportaya.auditoria.dominio;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lo que la ley obliga a guardar aunque la persona pida borrar sus datos, dicho para ella: que es, hasta cuantos años y por que.
 *
 * <p>Sale del catalogo de retencion, no se escribe a mano. Lo que no tiene nombre propio aca se dice en general, sin detallarlo.
 */
public record LoQueSeConserva(String que, int anios, List<String> bases) {

    private static final String GENERAL = "Otros registros que nos exigen las normas";
    private static final Map<String, String> NOMBRES = Map.of(
            "expediente_cliente", "Tus documentos y datos de identidad",
            "documento_identidad", "Tus documentos y datos de identidad",
            "transaccion_billetera", "Tus movimientos y pagos",
            "movimiento_billetera", "Tus movimientos y pagos",
            "asiento_contable", "Tus movimientos y pagos",
            "pago", "Tus movimientos y pagos",
            "reclamo_cliente", "Tus reclamos",
            "registro_incumplimiento", "Tus atrasos y descargos",
            "registro_acceso_datos", "El registro de quién consultó tus datos");

    public static List<LoQueSeConserva> de(List<RetencionLegal.Politica> politicas) {
        Map<String, Integer> anios = new LinkedHashMap<>();
        Map<String, Set<String>> bases = new LinkedHashMap<>();
        for (var p : politicas) {
            String que = NOMBRES.getOrDefault(p.entidad(), GENERAL);
            int redondeados = Math.ceilDiv(p.mesesActiva() + p.mesesHistorica(), 12);
            anios.merge(que, redondeados, Math::max);
            var propias = bases.computeIfAbsent(que, k -> new LinkedHashSet<>());
            if (!GENERAL.equals(que)) {
                // Solo la cita: lo que sigue a la raya o al punto y coma es una nota interna.
                propias.add(p.baseLegal().split(" — |;", 2)[0].strip());
            }
        }
        return anios.entrySet().stream()
                .map(e -> new LoQueSeConserva(e.getKey(), e.getValue(), List.copyOf(bases.get(e.getKey()))))
                .sorted(java.util.Comparator.comparing((LoQueSeConserva c) -> GENERAL.equals(c.que()))
                        .thenComparing(LoQueSeConserva::que))
                .toList();
    }
}
