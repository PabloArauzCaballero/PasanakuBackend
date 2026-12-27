package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · si lo que hay en custodia es lo que tiene que haber. Cada prueba se deshace: la base se comparte. */
class CUIndicadoresDeCustodiaTest extends BaseDeIndicadoresDeTesoreria {

    @Test
    @DisplayName(
            "cuadre: comprar no mejora la cobertura; si falta plata en custodia, se ve; y lo que está en camino cuenta")
    void coberturaConNegocios() {
        // Se deshace al terminar: otras pruebas de esta base esperan ser las que siembran 2.3.02, y estos saldos no son
        // suyos.
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            // Con la conexion de la transaccion: `contable` usa otra y dejaria las cuentas creadas.
            var enEsta = new FixturaDeNucleoFinanciero(dsl);
            crearSiFalta(enEsta, "2.1.04", "PASIVO", "ACREEDORA");
            crearSiFalta(enEsta, "2.3.02", "PASIVO", "ACREEDORA");
            crearSiFalta(enEsta, "5.9.99", "EGRESO", "DEUDORA");
            coberturaPasoAPaso();
        });
    }

    private void coberturaPasoAPaso() {
        asiento("1890-02-01", "1.1.01", "2.1.01", "1000.00", null);
        assertThat(cobertura("1890-02-01")).isEqualByComparingTo("1");

        asiento("1890-02-02", "2.1.01", "2.3.02", "300.00", null);
        assertThat(cobertura("1890-02-02")).as("la compra").isEqualByComparingTo("1");
        assertThat(valor(calcular("1890-02-02"), "DINERO_DE_NEGOCIOS")).isEqualByComparingTo("300.00");

        asiento("1890-02-03", "5.9.99", "1.1.01", "300.00", null);
        assertThat(cobertura("1890-02-03")).as("faltan 300 en custodia").isEqualByComparingTo("0.7");

        asiento("1890-02-04", "1.1.01", "2.1.04", "300.00", null);
        assertThat(cobertura("1890-02-04"))
                .as("lo recibido sin identificar también se debe: 1000 de 1300")
                .isEqualByComparingTo("0.7692");

        asiento("1890-02-05", "1.1.02", "2.1.03", "500.00", null);
        assertThat(cobertura("1890-02-05"))
                .as("con lo ya en custodia: 1000 de 1800")
                .isEqualByComparingTo("0.5556");
        assertThat(valor(calcular("1890-02-05"), "COBERTURA_CON_LO_EN_CAMINO"))
                .as("contando lo que está en camino: 1500 de 1800")
                .isEqualByComparingTo("0.8333");
        assertThat(valor(calcular("1890-02-05"), "DIFERENCIA_DE_CUSTODIA")).isEqualByComparingTo("-800.00");
        assertThat(valor(calcular("1890-02-05"), "DIFERENCIA_CON_LO_EN_CAMINO")).isEqualByComparingTo("-300.00");
        assertThat(valor(calcular("1890-02-02"), "DIFERENCIA_DE_CUSTODIA"))
                .as("cuadra: es un cero de verdad")
                .isEqualByComparingTo("0");

        // El caso de R2: el fondo cubrio y despues pago quien debia. Entra plata y nadie pasa a ser acreedor.
        asiento("1890-02-07", "1.1.01", "5.9.99", "900.00", null);
        assertThat(valor(calcular("1890-02-07"), "DIFERENCIA_DE_CUSTODIA"))
                .as("lo que sobra tambien se ve")
                .isEqualByComparingTo("100.00");
        assertThat(valor(calcular("1890-02-05"), "DINERO_POR_LIQUIDAR")).isEqualByComparingTo("500.00");
        assertThat(valor(calcular("1890-02-05"), "DINERO_EN_CUSTODIA")).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("cuadre: una comisión de 100 en custodia está explicada, y no tapa un faltante de 60")
    void laComisionNoTapaUnFaltante() {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            var enEsta = new FixturaDeNucleoFinanciero(dsl);
            crearSiFalta(enEsta, "4.1.01", "INGRESO", "ACREEDORA");
            crearSiFalta(enEsta, "2.2.01", "PASIVO", "ACREEDORA");
            crearSiFalta(enEsta, "1.2.01", "ACTIVO", "DEUDORA");
            crearSiFalta(enEsta, "5.9.99", "EGRESO", "DEUDORA");

            asiento("1891-02-01", "1.1.01", "2.1.01", "1000.00", null);
            asiento("1891-02-02", "1.2.01", "4.1.01", "87.00", null);
            asiento("1891-02-02", "1.2.01", "2.2.01", "13.00", null);
            assertThat(sinExplicar("1891-02-02")).as("devengada, sin cobrar").isEqualByComparingTo("0");

            asiento("1891-02-03", "2.1.01", "1.2.01", "100.00", null);
            var cobrada = calcular("1891-02-03");
            assertThat(valor(cobrada, "DINERO_EN_CUSTODIA")).isEqualByComparingTo("1000.00");
            assertThat(valor(cobrada, "DINERO_DE_CLIENTES")).isEqualByComparingTo("900.00");
            assertThat(valor(cobrada, "COMISIONES_RETENIDAS")).isEqualByComparingTo("100.00");
            assertThat(sinExplicar("1891-02-03")).isEqualByComparingTo("0");

            asiento("1891-02-04", "5.9.99", "1.1.01", "60.00", null);
            assertThat(sinExplicar("1891-02-04")).as("faltan 60").isEqualByComparingTo("-60.00");
            assertThat(cobertura("1891-02-04"))
                    .as("a los clientes les alcanza: por eso la cobertura sola no lo muestra")
                    .isGreaterThan(BigDecimal.ONE);
        });
    }

    @Test
    @DisplayName(
            "cuadre: recargo, cobertura, entrega y pago del moroso no dejan nada sin explicar; lo que va en camino envejece")
    void laSecuenciaDelMoroso() {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            var enEsta = new FixturaDeNucleoFinanciero(dsl);
            crearSiFalta(enEsta, "1.2.02", "ACTIVO", "DEUDORA");

            asiento("1892-02-01", "1.1.01", "2.1.01", "1000.00", null);
            asiento("1892-02-01", "2.1.01", "2.1.02", "300.00", null);
            asiento("1892-02-01", "1.1.01", "2.1.03", "200.00", null);
            asiento("1892-02-02", "1.2.02", "2.1.03", "5.00", null);
            assertThat(contandoElCamino("1892-02-02")).as("recargo").isEqualByComparingTo("0");

            asiento("1892-02-03", "2.1.03", "2.1.02", "100.00", null);
            asiento("1892-02-03", "1.2.02", "2.1.03", "100.00", null);
            assertThat(contandoElCamino("1892-02-03")).as("cobertura").isEqualByComparingTo("0");
            assertThat(valor(calcular("1892-02-03"), "DEUDA_AL_FONDO")).isEqualByComparingTo("105.00");
            assertThat(valor(calcular("1892-02-03"), "DIAS_EN_CAMINO"))
                    .as("no hay nada en camino")
                    .isNull();

            asiento("1892-02-04", "2.1.02", "1.1.01", "400.00", null);
            assertThat(contandoElCamino("1892-02-04")).as("entrega").isEqualByComparingTo("0");

            asiento("1892-02-05", "1.1.02", "1.2.02", "40.00", null);
            asiento("1892-02-10", "1.1.02", "1.2.02", "65.00", null);
            assertThat(contandoElCamino("1892-02-10")).as("pago").isEqualByComparingTo("0");
            assertThat(valor(calcular("1892-02-10"), "DIAS_EN_CAMINO")).isEqualByComparingTo("5");

            asiento("1892-02-11", "1.1.01", "1.1.02", "40.00", null);
            assertThat(valor(calcular("1892-02-12"), "DIAS_EN_CAMINO"))
                    .as("llegó lo primero: lo más viejo es del 10")
                    .isEqualByComparingTo("2");
            assertThat(contandoElCamino("1892-02-12")).isEqualByComparingTo("0");
        });
    }

    @Test
    @DisplayName("cuadre: el fondo de garantía en negativo no tapa lo que les falta a las personas")
    void unNegativoNoCompensa() {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            asiento("1892-05-01", "1.1.01", "2.1.01", "1000.00", null);
            asiento("1892-05-02", "2.1.01", "1.1.01", "0.01", null);
            assertThat(contandoElCamino("1892-05-02")).isEqualByComparingTo("0");

            asiento("1892-05-03", "2.1.03", "1.1.01", "0.01", null);
            var c = calcular("1892-05-03");
            assertThat(valor(c, "DIFERENCIA_CON_LO_EN_CAMINO"))
                    .as("se deben 999,99 y hay 999,98")
                    .isEqualByComparingTo("-0.01");
            assertThat(valor(c, "DINERO_DE_CLIENTES")).isEqualByComparingTo("999.99");
            assertThat(valor(c, "COBERTURA_DE_CUSTODIA"))
                    .as("falta un centavo: no puede decir 1")
                    .isEqualByComparingTo("0.9999");
            assertThat(valor(c, "NEGATIVO_FONDO")).as("cuál y por cuánto").isEqualByComparingTo("-0.01");
            assertThat(valor(c, "NEGATIVO_PERSONAS")).isEqualByComparingTo("0");
        });
    }

    @Test
    @DisplayName(
            "cuadre: con custodia de sobra no falta plata, pero el negativo se ve; la custodia en negativo empeora el faltante")
    void elNegativoSeVeAunqueNoFalte() {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            asiento("1892-06-01", "1.1.01", "2.1.01", "100.00", null);
            asiento("1892-06-02", "2.1.03", "2.1.02", "30.00", null);
            crearSiFalta(new FixturaDeNucleoFinanciero(dsl), "3.9.99", "PATRIMONIO", "ACREEDORA");
            asiento("1892-06-03", "1.1.01", "3.9.99", "50.00", null);
            var c = calcular("1892-06-03");
            assertThat(valor(c, "DIFERENCIA_CON_LO_EN_CAMINO"))
                    .as("se deben 130 y hay 150")
                    .isEqualByComparingTo("20.00");
            assertThat(valor(c, "NEGATIVO_FONDO")).isEqualByComparingTo("-30.00");

            asiento("1892-06-04", "3.9.99", "1.1.01", "160.00", null);
            assertThat(contandoElCamino("1892-06-04"))
                    .as("la custodia queda en -10 y se deben 130")
                    .isEqualByComparingTo("-140.00");
        });
    }

    @Test
    @DisplayName(
            "cuadre: la deuda del moroso solo explica lo que le falta al fondo, no lo que les falta a las personas")
    void laDeudaNoTapaOtroFaltante() {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            crearSiFalta(new FixturaDeNucleoFinanciero(dsl), "1.2.02", "ACTIVO", "DEUDORA");
            asiento("1892-07-01", "1.1.01", "2.1.01", "1000.00", null);
            asiento("1892-07-01", "2.1.01", "2.1.02", "300.00", null);
            asiento("1892-07-02", "1.2.02", "2.1.03", "5.00", null);
            assertThat(contandoElCamino("1892-07-02")).as("recargo").isEqualByComparingTo("0");

            asiento("1892-07-03", "2.1.03", "2.1.02", "100.00", null);
            asiento("1892-07-03", "1.2.02", "2.1.03", "100.00", null);
            asiento("1892-07-04", "2.1.02", "1.1.01", "400.00", null);
            var c = calcular("1892-07-04");
            assertThat(valor(c, "DIFERENCIA_CON_LO_EN_CAMINO"))
                    .as("el fondo cubrio sin plata: se deben 700 y hay 600")
                    .isEqualByComparingTo("-100.00");
            assertThat(valor(c, "NEGATIVO_FONDO")).isEqualByComparingTo("-100.00");
            assertThat(valor(c, "DINERO_DE_CLIENTES")).isEqualByComparingTo("700.00");

            asiento("1892-07-05", "1.1.02", "1.2.02", "105.00", null);
            assertThat(contandoElCamino("1892-07-05")).as("pago el moroso").isEqualByComparingTo("0");
        });
    }

    @Test
    @DisplayName("cuadre: comisiones sin cobrar cuyo ingreso ya se llevó a otra cuenta no tapan un faltante")
    void loRetenidoNoBajaDeCero() {
        transaccion.executeWithoutResult(t -> {
            t.setRollbackOnly();
            var enEsta = new FixturaDeNucleoFinanciero(dsl);
            crearSiFalta(enEsta, "1.2.01", "ACTIVO", "DEUDORA");
            crearSiFalta(enEsta, "4.1.01", "INGRESO", "ACREEDORA");
            crearSiFalta(enEsta, "3.9.99", "PATRIMONIO", "ACREEDORA");
            asiento("1892-08-01", "1.1.01", "2.1.01", "1000.00", null);
            asiento("1892-08-01", "1.2.01", "4.1.01", "100.00", null);
            asiento("1892-08-02", "4.1.01", "3.9.99", "100.00", null);
            assertThat(contandoElCamino("1892-08-02")).isEqualByComparingTo("0");

            asiento("1892-08-03", "3.9.99", "1.1.01", "50.00", null);
            assertThat(contandoElCamino("1892-08-03"))
                    .as("se deben 1.000 y hay 950")
                    .isEqualByComparingTo("-50.00");
        });
    }

    private BigDecimal contandoElCamino(String dia) {
        return valor(calcular(dia), "DIFERENCIA_CON_LO_EN_CAMINO");
    }

    private BigDecimal sinExplicar(String dia) {
        return valor(calcular(dia), "DIFERENCIA_DE_CUSTODIA");
    }

    private BigDecimal cobertura(String dia) {
        return valor(calcular(dia), "COBERTURA_DE_CUSTODIA");
    }
}
