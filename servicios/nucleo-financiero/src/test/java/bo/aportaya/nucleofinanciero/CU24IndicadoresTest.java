package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.IndicadoresDePublicidad;
import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · ingresos por publicidad contra el mayor, con asientos sinteticos que se deshacen al terminar. */
class CU24IndicadoresTest extends BaseDeIndicadoresDeTesoreria {

    private final IndicadoresDePublicidad publicitarios =
            new IndicadoresDePublicidad(new IndicadoresDelMayorRepositorio());

    private Calculado publicidad(String periodo) {
        return calcular(publicitarios, periodo).stream()
                .filter(c -> c.indicador().codigo().equals("INGRESOS_PUBLICIDAD")
                        && c.indicador().moneda() == Moneda.BOB)
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("Dado asientos de publicidad, de comisiones y el reverso de uno de publicidad"
            + " · Cuando se calculan los ingresos por publicidad del mes"
            + " · Entonces es el haber menos el debe de las cuentas 4.2 y solo lo ve el libro")
    void ingresosDelMes() {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            var enEsta = new FixturaDeNucleoFinanciero(dsl);
            crearSiFalta(enEsta, "1.2.03", "ACTIVO", "DEUDORA");
            crearSiFalta(enEsta, "4.1.01", "INGRESO", "ACREEDORA");
            crearSiFalta(enEsta, "4.2.01", "INGRESO", "ACREEDORA");
            asiento("1887-03-05", "1.2.03", "4.2.01", "300.00", null);
            UUID devuelta = asiento("1887-03-06", "1.2.03", "4.2.01", "40.50", null);
            asiento("1887-03-07", "4.2.01", "1.2.03", "40.50", devuelta);
            asiento("1887-03-08", "2.1.01", "4.1.01", "99.00", null);

            Calculado marzo = publicidad("1887-03");

            assertThat(marzo.indicador().valor())
                    .isEqualByComparingTo("300.00")
                    .isEqualByComparingTo(dsl.fetchSingle(
                                    """
                                    SELECT SUM(m.haber - m.debe) FROM nucleo_financiero.movimiento_contable m
                                      JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                                      JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                                     WHERE c.codigo = '4.2.01' AND a.fecha >= TIMESTAMPTZ '1887-03-01 00:00:00-04'
                                       AND a.fecha < TIMESTAMPTZ '1887-04-01 00:00:00-04'
                                    """)
                            .get(0, BigDecimal.class));
            assertThat(marzo.soloLibro()).isTrue();
        });
    }

    @Test
    @DisplayName("Dado un mes sin asientos de publicidad"
            + " · Cuando se calculan los ingresos por publicidad del mes"
            + " · Entonces no hay valor")
    void sinAsientos() {
        assertThat(publicidad("1887-09").indicador().motivo()).isEqualTo(Motivo.SIN_DATOS);
    }
}
