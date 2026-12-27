package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.IndicadoresDeResultado;
import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · H1.S3.M5 — ingresos, gastos y resultado contra el mayor, con asientos sinteticos. */
class CUIndicadoresDeResultadoTest extends BaseDeIndicadoresDeTesoreria {

    private final IndicadoresDeResultado resultado = new IndicadoresDeResultado(new SaldosDelMayorRepositorio());

    /** Se deshace al terminar: estos asientos son anteriores a los de otras pruebas y les cambiarian el saldo. */
    private void sinDejarRastro(Runnable prueba) {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            var enEsta = new FixturaDeNucleoFinanciero(dsl);
            crearSiFalta(enEsta, "4.1.01", "INGRESO", "ACREEDORA");
            crearSiFalta(enEsta, "4.2.01", "INGRESO", "ACREEDORA");
            crearSiFalta(enEsta, "5.1.01", "EGRESO", "DEUDORA");
            prueba.run();
        });
    }

    @Test
    @DisplayName("cuadre: el resultado es ingresos menos gastos, y lo devuelto resta el día en que se devuelve")
    void resultadoDelMes() {
        sinDejarRastro(() -> {
            asiento("1888-03-05", "2.1.01", "4.1.01", "100.00", null);
            asiento("1888-03-06", "1.1.01", "4.2.01", "30.00", null);
            asiento("1888-03-07", "5.1.01", "1.1.01", "150.25", null);
            UUID cobrado = asiento("1888-03-31", "2.1.01", "4.1.01", "10.00", null);
            asiento("1888-04-01", "4.1.01", "2.1.01", "10.00", cobrado);

            var marzo = calcular(resultado, "1888-03");
            assertThat(valor(marzo, "INGRESOS_TOTALES")).isEqualByComparingTo("140.00");
            assertThat(valor(marzo, "GASTOS_TOTALES")).isEqualByComparingTo("150.25");
            assertThat(valor(marzo, "RESULTADO")).as("se perdió plata").isEqualByComparingTo("-10.25");
            assertThat(valor(calcular(resultado, "1888-04"), "INGRESOS_TOTALES"))
                    .isEqualByComparingTo("-10.00");
            // La misma cuenta, directa sobre el mayor: ingresos y gastos juntos, haber menos debe.
            assertThat(dsl.fetchSingle(
                                    """
                                SELECT SUM(m.haber - m.debe) FROM nucleo_financiero.movimiento_contable m
                                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                                 WHERE (c.codigo LIKE '4%' OR c.codigo LIKE '5%')
                                   AND a.fecha >= TIMESTAMPTZ '1888-03-01 00:00:00-04'
                                   AND a.fecha < TIMESTAMPTZ '1888-04-01 00:00:00-04'
                                """)
                            .get(0, BigDecimal.class))
                    .isEqualByComparingTo("-10.25");
        });
    }

    @Test
    @DisplayName("límite: con ingresos y sin gastos asentados no hay resultado, no una ganancia inventada")
    void sinUnaDeLasPartes() {
        sinDejarRastro(() -> {
            asiento("1888-06-05", "2.1.01", "4.1.01", "100.00", null);

            var junio = calcular(resultado, "1888-06");
            assertThat(valor(junio, "INGRESOS_TOTALES")).isEqualByComparingTo("100.00");
            assertThat(motivos(junio, "GASTOS_TOTALES")).containsOnly(Motivo.SIN_DATOS);
            assertThat(motivos(junio, "RESULTADO")).containsOnly(Motivo.SIN_DATOS);
        });
    }

    @Test
    @DisplayName("privacidad: ninguno de los tres llega a las áreas, porque contienen a otro que ya ven")
    void soloParaElLibro() {
        assertThat(calcular(resultado, "1888-06")).hasSize(6).allMatch(Calculado::soloLibro);
    }

    private static List<Motivo> motivos(List<Calculado> calculados, String codigo) {
        return calculados.stream()
                .map(Calculado::indicador)
                .filter(i -> i.codigo().equals(codigo))
                .map(i -> i.motivo())
                .toList();
    }
}
