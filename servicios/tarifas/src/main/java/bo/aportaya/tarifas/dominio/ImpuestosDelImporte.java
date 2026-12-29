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
 * <p>Hay dos cuentas y manda un dato con vigencia. {@link Metodo#SEGUN_EL_PRECIO} es la de siempre: cada impuesto por separado,
 * redondeo bancario, sacado del importe si el precio ya lo incluye y sumado si no. Las otras dos rigen solo desde que
 * {@code catalogo.impuesto.segun_tipo_calculo} las enciende: por {@code tipo_calculo}, con el tercer decimal en 5 o mas hacia arriba.
 * En las dos, el centavo que no cae en ninguna linea nunca se pierde: el neto es lo que queda del total.
 */
public final class ImpuestosDelImporte {

    private static final int ESCALA = 2;
    private static final int PRECISION = 12;

    private ImpuestosDelImporte() {}

    /** Cual rige es un dato con vigencia, no codigo. */
    public enum Metodo {
        /** «Por dentro»: la alicuota se aplica al TOTAL facturado, que ya lo contiene. 13 % de 10,50 es 1,37. */
        INCLUIDO_EN_PRECIO,
        /** «Por fuera»: la alicuota se aplica al neto. Dentro de un total de 10,50 al 13 % hay 1,21. */
        SOBRE_PRECIO,
        /** La cuenta de siempre: no la decide el impuesto sino el precio del concepto. No se mezcla con las otras dos. */
        SEGUN_EL_PRECIO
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
        if (deSiempre(impuestos)) {
            return porSeparado(total, impuestos, true);
        }
        BigDecimal neto = total.monto()
                .multiply(BigDecimal.ONE.subtract(suma(impuestos, Metodo.INCLUIDO_EN_PRECIO)))
                .divide(BigDecimal.ONE.add(suma(impuestos, Metodo.SOBRE_PRECIO)), PRECISION, RoundingMode.HALF_UP);
        var lineas = lineas(neto, total.monto(), total, impuestos);
        Dinero queda = total;
        for (Linea l : lineas) {
            queda = queda.menos(l.monto());
        }
        return new Resultado(queda, total, lineas);
    }

    /** El importe es el neto: se calcula cuanto hay que sumarle para que, facturado, queden justo los impuestos. */
    public static Resultado sumadosA(Dinero neto, List<Vigente> impuestos) {
        if (deSiempre(impuestos)) {
            return porSeparado(neto, impuestos, false);
        }
        BigDecimal total = neto.monto()
                .multiply(BigDecimal.ONE.add(suma(impuestos, Metodo.SOBRE_PRECIO)))
                .divide(
                        BigDecimal.ONE.subtract(suma(impuestos, Metodo.INCLUIDO_EN_PRECIO)),
                        PRECISION,
                        RoundingMode.HALF_UP);
        var lineas = lineas(neto.monto(), total, neto, impuestos);
        Dinero facturado = neto;
        for (Linea l : lineas) {
            facturado = facturado.mas(l.monto());
        }
        return new Resultado(neto, facturado, lineas);
    }

    private static boolean deSiempre(List<Vigente> impuestos) {
        long sinEncender = impuestos.stream()
                .filter(i -> i.metodo() == Metodo.SEGUN_EL_PRECIO)
                .count();
        if (sinEncender != 0 && sinEncender != impuestos.size()) {
            throw new IllegalArgumentException("Los impuestos de un importe se calculan todos con la misma cuenta");
        }
        return sinEncender == impuestos.size();
    }

    private static Resultado porSeparado(Dinero importe, List<Vigente> impuestos, boolean incluidos) {
        List<Linea> lineas = new ArrayList<>();
        Dinero suma = Dinero.cero(importe.moneda());
        for (Vigente i : impuestos) {
            BigDecimal producto = importe.monto().multiply(i.alicuota());
            Dinero monto = Dinero.de(
                    incluidos
                            ? producto.divide(BigDecimal.ONE.add(i.alicuota()), ESCALA, RoundingMode.HALF_EVEN)
                            : producto.setScale(ESCALA, RoundingMode.HALF_EVEN),
                    importe.moneda());
            suma = suma.mas(monto);
            lineas.add(new Linea(i, monto));
        }
        return incluidos
                ? new Resultado(importe.menos(suma), importe, List.copyOf(lineas))
                : new Resultado(importe, importe.mas(suma), List.copyOf(lineas));
    }

    /** Las dos cuentas usan la misma base: el total para lo que va por dentro y el neto para lo que va por fuera. */
    private static List<Linea> lineas(BigDecimal neto, BigDecimal total, Dinero moneda, List<Vigente> impuestos) {
        List<Linea> lineas = new ArrayList<>();
        for (Vigente i : impuestos) {
            BigDecimal base = i.metodo() == Metodo.INCLUIDO_EN_PRECIO ? total : neto;
            lineas.add(new Linea(i, alCentavo(base.multiply(i.alicuota()), moneda)));
        }
        return List.copyOf(lineas);
    }

    private static BigDecimal suma(List<Vigente> impuestos, Metodo metodo) {
        BigDecimal suma = impuestos.stream()
                .filter(i -> i.metodo() == metodo)
                .map(Vigente::alicuota)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (metodo == Metodo.INCLUIDO_EN_PRECIO && suma.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("Los impuestos por dentro no pueden llegar al total");
        }
        return suma;
    }

    private static Dinero alCentavo(BigDecimal monto, Dinero deEstaMoneda) {
        return Dinero.de(monto.setScale(ESCALA, RoundingMode.HALF_UP), deEstaMoneda.moneda());
    }
}
