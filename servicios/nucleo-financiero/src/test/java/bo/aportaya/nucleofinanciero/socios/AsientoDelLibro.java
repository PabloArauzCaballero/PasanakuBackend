package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.DSLContext;

/** Las patas de una transaccion del libro con debe/haber y su suma: el asiento que la regla 91.6.1 pide pegar. */
final class AsientoDelLibro {

    private AsientoDelLibro() {}

    static String de(DSLContext dsl, UUID transaccionId) {
        var filas = dsl.fetch(
                """
                SELECT m.orden, c.tipo, m.sentido, m.monto
                  FROM nucleo_financiero.movimiento_billetera m
                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                 WHERE m.transaccion_id = ? ORDER BY m.orden
                """,
                transaccionId);
        var texto = new StringBuilder();
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (var f : filas) {
            BigDecimal monto = f.get(3, BigDecimal.class);
            boolean esDebito = "DEBITO".equals(f.get(2, String.class));
            debe = esDebito ? debe.add(monto) : debe;
            haber = esDebito ? haber : haber.add(monto);
            texto.append(" | ")
                    .append(f.get(0, Integer.class))
                    .append(' ')
                    .append(f.get(1, String.class))
                    .append(esDebito ? " DEBE " : " HABER ")
                    .append(monto.toPlainString());
        }
        assertThat(debe).isEqualByComparingTo(haber);
        return texto + " | SUMA debe=" + debe.toPlainString() + " haber=" + haber.toPlainString();
    }
}
