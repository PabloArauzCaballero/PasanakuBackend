package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Asigna el residuo de un reparto inexacto (F3.S3.M8): de a un centavo, empezando por
 * el participante de mayor nivel de puntualidad y, a igual nivel, por el que sale
 * primero en el sorteo del grupo. El residuo nunca se pierde (regla 91.6.5): la suma
 * repartida es igual al total.
 *
 * <p>Se reparte por piso (hacia abajo) cada parte y lo que sobra, siempre menor a un
 * centavo por participante, se reasigna en vueltas de un centavo.
 */
public final class ResiduoDeRedondeo {

    private static final BigDecimal CENTAVO = new BigDecimal("0.01");

    private ResiduoDeRedondeo() {}

    /** {@code nivel}: mayor numero = mas puntual. {@code ordenDeSorteo}: menor = antes. */
    public record Parte(UUID participanteId, BigDecimal peso, int nivel, int ordenDeSorteo) {}

    public record Asignacion(UUID participanteId, Dinero monto) {}

    public static List<Asignacion> repartir(Dinero total, List<Parte> partes) {
        if (partes.isEmpty()) {
            throw new IllegalArgumentException("No hay participantes entre quienes repartir.");
        }
        if (total.esNegativo()) {
            throw new IllegalArgumentException("El total a repartir no puede ser negativo.");
        }
        var moneda = total.moneda();
        BigDecimal pesoTotal = partes.stream().map(Parte::peso).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pesoTotal.signum() <= 0 || partes.stream().anyMatch(p -> p.peso().signum() < 0)) {
            throw new IllegalArgumentException("Los pesos deben ser no negativos y sumar mas que cero.");
        }

        var asignado = new ArrayList<BigDecimal>();
        BigDecimal suma = BigDecimal.ZERO;
        for (Parte p : partes) {
            BigDecimal piso = total.monto()
                    .multiply(p.peso())
                    .divide(pesoTotal, Dinero.ESCALA, java.math.RoundingMode.DOWN);
            asignado.add(piso);
            suma = suma.add(piso);
        }

        long centavos = total.monto().subtract(suma).divide(CENTAVO).longValueExact();
        var orden = new ArrayList<Integer>();
        for (int i = 0; i < partes.size(); i++) {
            if (partes.get(i).peso().signum() > 0) {
                orden.add(i);
            }
        }
        orden.sort(Comparator.<Integer>comparingInt(i -> -partes.get(i).nivel())
                .thenComparingInt(i -> partes.get(i).ordenDeSorteo()));
        for (long k = 0; k < centavos; k++) {
            int i = orden.get((int) (k % orden.size()));
            asignado.set(i, asignado.get(i).add(CENTAVO));
        }

        var resultado = new ArrayList<Asignacion>();
        for (int i = 0; i < partes.size(); i++) {
            resultado.add(new Asignacion(partes.get(i).participanteId(), Dinero.de(asignado.get(i), moneda)));
        }
        return List.copyOf(resultado);
    }
}
