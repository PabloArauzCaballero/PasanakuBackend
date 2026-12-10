package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D23 · la entrega que descuenta la deuda propia cubierta por el fondo: el asiento propuesto por {@code entregas} acredita
 * la RESERVA del fondo (vuelve al fondo) y el mayor lo registra una vez. El productor es un doble de CONTRATO con la forma de
 * {@code AsientoDeEntrega.comoCarga}. Importes y cuentas sinteticos.
 */
class CU24EntregaConReposicionTest extends BaseDeEventosDeAsientos {

    @BeforeAll
    static void mapeoDelDesembolso() {
        String codigo = "L.DES.BOB." + UUID.randomUUID().toString().substring(0, 6);
        fixtura.cuentaDeMovimiento(codigo, "ACTIVO", "DEUDORA", "BOB");
        MAPEO.put("DESEMBOLSO_CONFIRMADO.BOB", codigo);
    }

    private BigDecimal saldoDe(String logica) {
        return (BigDecimal) dsl.fetchOne(
                        """
                SELECT COALESCE(SUM(m.haber - m.debe), 0) FROM nucleo_financiero.movimiento_contable m
                JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE c.codigo = ?
                """,
                        MAPEO.get(logica + ".BOB"))
                .get(0);
    }

    @Test
    @DisplayName(
            "cuadre: con la deuda cubierta por el fondo (D23): D pozo 1000 = H desembolso 900 + H reserva del fondo 100, una vez, y la reserva sube 100")
    void laDeudaVuelveALaReserva() {
        UUID entrega = UUID.randomUUID();
        var asiento = JSON.createObjectNode().put("origenTipo", "ENTREGA").put("origenId", entrega.toString());
        var ps = asiento.putArray("partidas");
        for (var linea : List.of(
                new String[] {"POZO_GRUPO", "1000.00", "0.00"},
                new String[] {"DESEMBOLSO_CONFIRMADO", "0.00", "900.00"},
                new String[] {"FONDO_DE_GARANTIA", "0.00", "100.00"})) {
            ps.addObject()
                    .put("cuenta", linea[0])
                    .put("debe", linea[1])
                    .put("haber", linea[2])
                    .put("moneda", "BOB");
        }
        var e = evento(
                UUID.randomUUID(),
                "entregas.desembolso_acreditado",
                JSON.createObjectNode().set("asiento", asiento));
        BigDecimal reservaAntes = saldoDe("FONDO_DE_GARANTIA");

        var primera = procesar(e);
        var segunda = procesar(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(asientos(entrega)).isEqualTo(1);
        var f = dsl.fetchOne(
                "SELECT SUM(debe), SUM(haber), count(*) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                primera.asientoId().orElseThrow());
        assertThat(f.get(0).toString()).isEqualTo("1000.00").isEqualTo(f.get(1).toString());
        assertThat(((Number) f.get(2)).intValue()).isEqualTo(3);
        assertThat(saldoDe("FONDO_DE_GARANTIA").subtract(reservaAntes)).isEqualByComparingTo("100.00");
        System.out.println("ASIENTO | entrega con deuda cubierta por el fondo | debe=" + f.get(0) + " haber=" + f.get(1)
                + " lineas=" + f.get(2) + " | consumido 2 veces -> asientos=" + 1 + " | reserva del fondo +"
                + saldoDe("FONDO_DE_GARANTIA").subtract(reservaAntes));
    }
}
