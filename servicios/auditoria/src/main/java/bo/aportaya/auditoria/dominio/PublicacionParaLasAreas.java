package bo.aportaya.auditoria.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

/**
 * Lo que ven las areas de un indicador con personas detras (ADR-098). Pura.
 *
 * <p>La regla de fondo: UNA publicacion por mes, que no cambia, y el año como cuenta de los meses ya publicados. Como el dia no
 * se ve y el año no agrega nada que no se supiera, no queda nada de que restar.
 */
public final class PublicacionParaLasAreas {

    /** Por que un valor no se ve. Los nombres son los del contrato ({@code motivoOculto}). */
    public enum MotivoOculto {
        /** Combina saldos: lo ve solo quien ya ve cada movimiento en el libro. */
        SOLO_LIBRO,
        /** Es de un dia: se publica el mes. */
        SOLO_POR_MES,
        /** Es un año al que le falta algun mes publicado. */
        FALTAN_MESES,
        POCAS_PERSONAS,
        /** El servicio no dijo cuantas personas hay detras, o cuanto puso cada una: no va a salir. */
        SIN_MEDIR,
        /** Una sola persona puso casi todo: otra que participo podria calcular cuanto (regla del p %). */
        UNA_PARTE_DOMINA,
        /** Se publica cuando paso una semana del cierre. */
        TODAVIA_NO,
        /** Se calculo despues de esa semana, y lo publicado no cambia: no va a salir. */
        FUERA_DE_PLAZO
    }

    /** Un mes ya publicado. */
    public record Mes(BigDecimal valor, long casos) {}

    private PublicacionParaLasAreas() {}

    /** Quien ve el libro no pasa por la publicacion: ya ve cada movimiento. Una cantidad total, sin minimo, la ven todos. */
    public static boolean seVeDirecto(Publico publico, int minimo, boolean importe, boolean soloLibro) {
        return minimo <= 0 || (publico == Publico.LIBRO && (importe || soloLibro));
    }

    /** Por que no se ve algo que no esta publicado. */
    public static MotivoOculto motivo(
            String periodo,
            int minimo,
            Optional<Integer> personas,
            Optional<BigDecimal> margen,
            BigDecimal margenMinimo,
            boolean importe,
            boolean soloLibro,
            boolean aTiempo) {
        if (soloLibro) {
            return MotivoOculto.SOLO_LIBRO;
        }
        if (periodo.length() == 10) {
            return MotivoOculto.SOLO_POR_MES;
        }
        if (periodo.length() == 4) {
            return MotivoOculto.FALTAN_MESES;
        }
        if (personas.isEmpty() || (importe && margen.isEmpty())) {
            return MotivoOculto.SIN_MEDIR;
        }
        if (personas.filter(p -> p >= minimo).isEmpty()) {
            return MotivoOculto.POCAS_PERSONAS;
        }
        if (margen.filter(m -> m.compareTo(margenMinimo) < 0).isPresent()) {
            return MotivoOculto.UNA_PARTE_DOMINA;
        }
        return aTiempo ? MotivoOculto.TODAVIA_NO : MotivoOculto.FUERA_DE_PLAZO;
    }

    /**
     * El año, SOLO con lo que ya se publico de sus meses, del primero al ultimo: la suma si es dinero, el cierre si es un saldo,
     * y si es una tasa o un promedio, el de los meses con el peso de sus casos.
     */
    public static Mes delAnio(List<Mes> meses, boolean importe, boolean esSaldo, int decimales) {
        if (esSaldo) {
            return meses.getLast();
        }
        long casos = meses.stream().mapToLong(Mes::casos).sum();
        if (importe) {
            return new Mes(meses.stream().map(Mes::valor).reduce(BigDecimal.ZERO, BigDecimal::add), casos);
        }
        BigDecimal peso = meses.stream()
                .map(m -> m.valor().multiply(BigDecimal.valueOf(m.casos())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // HALF_EVEN, como cada mes. No es dinero: es una tasa.
        return new Mes(
                casos == 0
                        ? BigDecimal.ZERO
                        : peso.divide(BigDecimal.valueOf(casos), decimales, RoundingMode.HALF_EVEN),
                casos);
    }
}
