package bo.aportaya.tarifas.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Condicion 155 · los impuestos de un importe. Es la UNICA cuenta: la usan la comision, la factura y los servicios que facturan
 * otra cosa. Puro: recibe los impuestos que regian en la fecha de la factura, cada uno con su alicuota y su metodo.
 *
 * <p>Cada impuesto se redondea al centavo como lo hace Impuestos Nacionales: con el tercer decimal en 5 o mas, sube. El centavo que
 * no cae en ninguna linea nunca se pierde: el neto es lo que queda del total.
 */
public final class ImpuestosDelImporte {

    private static final int ESCALA = 2;
    private static final int PRECISION = 12;

    private ImpuestosDelImporte() {}

    /** Los dos metodos de {@code catalogo.impuesto.tipo_calculo}. Cual rige es un dato con vigencia, no codigo. */
    public enum Metodo {
        /** «Por dentro»: la alicuota se aplica al TOTAL facturado, que ya lo contiene. 13 % de 10,50 es 1,37. */
        INCLUIDO_EN_PRECIO,
        /** «Por fuera»: la alicuota se aplica al neto. Dentro de un total de 10,50 al 13 % hay 1,21. */
        SOBRE_PRECIO
    }

    /** @param id la version del catalogo que se uso. */
    public record Vigente(UUID id, String codigo, BigDecimal alicuota, Metodo metodo) {
        public Vigente {
            if (alicuota.signum() < 0 || alicuota.compareTo(BigDecimal.ONE) >= 0) {
                throw new IllegalArgumentException("La alicuota es una fraccion: 0.13 es 13 %");
            }
        }
    }

    public record Linea(Vigente impuesto, Dinero monto) {}

    public record Resultado(Dinero neto, Dinero total, List<Linea> lineas) {
        public Dinero impuestos() {
            return total.menos(neto);
        }
    }

    /** El importe ya los contiene: es lo que paga la persona, y se saca cuanto es impuesto. */
    public static Resultado contenidosEn(Dinero total, List<Vigente> impuestos) {
        List<Linea> lineas = new ArrayList<>();
        Dinero neto = total;
        for (Vigente i : impuestos) {
            BigDecimal monto = total.monto().multiply(i.alicuota());
            if (i.metodo() == Metodo.SOBRE_PRECIO) {
                monto = monto.divide(BigDecimal.ONE.add(i.alicuota()), PRECISION, RoundingMode.HALF_UP);
            }
            Linea linea = new Linea(i, alCentavo(monto, total));
            lineas.add(linea);
            neto = neto.menos(linea.monto());
        }
        return new Resultado(neto, total, List.copyOf(lineas));
    }

    /** El importe es el neto: se calcula cuanto hay que sumarle para que, facturado, queden justo los impuestos. */
    public static Resultado sumadosA(Dinero neto, List<Vigente> impuestos) {
        BigDecimal porDentro = BigDecimal.ZERO;
        BigDecimal porFuera = BigDecimal.ZERO;
        for (Vigente i : impuestos) {
            if (i.metodo() == Metodo.INCLUIDO_EN_PRECIO) {
                porDentro = porDentro.add(i.alicuota());
            } else {
                porFuera = porFuera.add(i.alicuota());
            }
        }
        if (porDentro.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("Los impuestos por dentro no pueden llegar al total");
        }
        BigDecimal total = neto.monto()
                .multiply(BigDecimal.ONE.add(porFuera))
                .divide(BigDecimal.ONE.subtract(porDentro), PRECISION, RoundingMode.HALF_UP);
        List<Linea> lineas = new ArrayList<>();
        Dinero suma = neto;
        for (Vigente i : impuestos) {
            BigDecimal base = i.metodo() == Metodo.INCLUIDO_EN_PRECIO ? total : neto.monto();
            Linea linea = new Linea(i, alCentavo(base.multiply(i.alicuota()), neto));
            lineas.add(linea);
            suma = suma.mas(linea.monto());
        }
        return new Resultado(neto, suma, List.copyOf(lineas));
    }

    private static Dinero alCentavo(BigDecimal monto, Dinero deEstaMoneda) {
        return Dinero.de(monto.setScale(ESCALA, RoundingMode.HALF_UP), deEstaMoneda.moneda());
    }
}
