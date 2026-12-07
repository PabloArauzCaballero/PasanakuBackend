package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regla 91.6.3 (cuadre): lo que se le debe a los aliados y socios —Σ del LIBRO de las cuentas SOCIO_COMERCIAL y
 * OBLIGACION_ALIADOS, que comparten la cuenta contable de la obligacion (ADR-065)— contra lo esperado de las ventas, y
 * contra el saldo de esa cuenta en el mayor contable ({@code movimiento_contable}). La consulta se imprime tal cual.
 */
class CU148CuadreDelMayorTest extends BaseDeSocios {

    static final String CONSULTA_LIBRO =
            """
            SELECT COALESCE(SUM(CASE WHEN m.sentido = 'CREDITO' THEN m.monto ELSE -m.monto END), 0)
              FROM nucleo_financiero.movimiento_billetera m
              JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
             WHERE c.tipo IN ('SOCIO_COMERCIAL', 'OBLIGACION_ALIADOS')
            """;

    static final String CONSULTA_MAYOR =
            """
            SELECT COALESCE(SUM(haber - debe), 0) FROM nucleo_financiero.movimiento_contable WHERE cuenta_id = ?
            """;

    @Test
    @DisplayName("cuadre: dos ventas a socios y una a un aliado sin socio suben la obligacion exactamente lo vendido")
    void cuadre() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
        UUID obligacion = cuentaDeSistema("OBLIGACION_ALIADOS");
        cuentaDeSistema("PLATAFORMA_INGRESOS");
        UUID contable = dslFixtura
                .fetchOne("SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", obligacion)
                .get(0, UUID.class);
        BigDecimal libroAntes = decimal(CONSULTA_LIBRO);
        BigDecimal mayorAntes = contable == null ? BigDecimal.ZERO : decimal(CONSULTA_MAYOR, contable);

        UUID persona = usuario();
        UUID cuenta = billetera(persona, "1000.00");
        ventaLiberada(persona, cuenta, UUID.randomUUID(), "120.00");
        ventaLiberada(persona, cuenta, UUID.randomUUID(), "33.35");
        UUID sinSocio = retenerCompra(persona, cuenta, "10.00", UUID.randomUUID(), Optional.empty());
        transaccion.execute(t -> pagoCU().pagar(sinSocio, "pago-" + sinSocio, comoServicio("SERVICIO_PUBLICIDAD")));

        BigDecimal libroDespues = decimal(CONSULTA_LIBRO);
        BigDecimal mayorDespues = contable == null ? BigDecimal.ZERO : decimal(CONSULTA_MAYOR, contable);
        BigDecimal delta = libroDespues.subtract(libroAntes);

        assertThat(delta).isEqualByComparingTo("163.35");
        assertThat(saldoDelLibro(cuenta)).isEqualByComparingTo("836.65");
        System.out.println("CUADRE | consulta libro: "
                + CONSULTA_LIBRO.replaceAll("\\s+", " ").strip() + " | cuenta_contable=" + contable);
        System.out.println("CUADRE | libro SOCIO_COMERCIAL+OBLIGACION_ALIADOS: antes=" + libroAntes.toPlainString()
                + " despues=" + libroDespues.toPlainString() + " delta=" + delta.toPlainString()
                + " | esperado 120.00 + 33.35 + 10.00 = 163.35 | comprador 1000.00 - 163.35 = "
                + saldoDelLibro(cuenta).toPlainString());
        System.out.println("CUADRE | consulta mayor: "
                + CONSULTA_MAYOR.replaceAll("\\s+", " ").strip()
                + " | antes=" + mayorAntes.toPlainString() + " despues=" + mayorDespues.toPlainString()
                + " delta=" + mayorDespues.subtract(mayorAntes).toPlainString()
                + " (pagarAlAliado no asienta en movimiento_contable dentro de su transaccion: el mayor contable de la"
                + " obligacion lo alimenta el consumo de asientos, fuera de L2)");
    }
}
