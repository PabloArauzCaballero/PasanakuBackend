package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * CU-245 · cuando esperaban varios, cada uno recibe en proporcion a lo que salio de su billetera. Se redondea hacia abajo y
 * los centavos que sobran van de a uno, por orden de identificador de billetera: la suma es siempre el importe exacto.
 */
public final class RepartoDeLoRecuperado {

    /** La menor unidad de un importe con dos decimales: el residuo se reparte de a una. */
    private static final BigDecimal CENTAVO = BigDecimal.valueOf(1, 2);

    private RepartoDeLoRecuperado() {}

    /** @param puso lo que salio de cada billetera en el movimiento original */
    public static Map<UUID, Dinero> repartir(Dinero monto, Map<UUID, Dinero> puso) {
        var ordenado = new TreeMap<>(puso);
        BigDecimal total = ordenado.values().stream().map(Dinero::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<UUID, BigDecimal> partes = new LinkedHashMap<>();
        BigDecimal repartido = BigDecimal.ZERO;
        for (var e : ordenado.entrySet()) {
            var parte = monto.monto().multiply(e.getValue().monto()).divide(total, 2, RoundingMode.DOWN);
            partes.put(e.getKey(), parte);
            repartido = repartido.add(parte);
        }
        var sobra = monto.monto().subtract(repartido);
        for (var e : partes.entrySet()) {
            if (sobra.signum() <= 0) {
                break;
            }
            e.setValue(e.getValue().add(CENTAVO));
            sobra = sobra.subtract(CENTAVO);
        }
        Map<UUID, Dinero> salida = new LinkedHashMap<>();
        partes.forEach((cuenta, parte) -> {
            if (parte.signum() > 0) {
                salida.put(cuenta, Dinero.de(parte, monto.moneda()));
            }
        });
        return salida;
    }
}
