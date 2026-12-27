package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lo que lee la alarma de custodia: en cuantas monedas falta o sobra. Cada prueba parte de esas cuentas en cero y se deshace:
 * la base se comparte. Los asientos los escribe el dueño, y pasan por el trigger que mueve el saldo (R-CTB-22).
 */
class CU24DiferenciaDeCustodiaTest extends BaseDeCustodia {

    @Test
    @DisplayName("cuadre: sin diferencia no avisa, y comprar, entregar o retirar no la crean")
    void cuadra() {
        desdeCero(d -> {
            assertThat(alarma(d)).as("sin movimientos").containsExactly(0, 0, 0, 0);
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "2.1.01", "2.1.02", "400.00");
            asiento(d, "2.1.01", "2.3.02", "300.00");
            asiento(d, "2.1.02", "1.1.01", "400.00");
            assertThat(alarma(d)).containsExactly(0, 0, 0, 0);
        });
    }

    @Test
    @DisplayName("cuadre: dice si falta o si sobra, por un centavo, y distingue lo que va en camino")
    void faltaSobraYEnCamino() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "1.1.02", "2.1.03", "50.00");
            assertThat(alarma(d)).as("lo del fondo va en camino").containsExactly(1, 0, 0, 0);

            asiento(d, "4.9.99", "1.1.01", "0.01");
            assertThat(alarma(d)).as("falta un centavo").containsExactly(1, 0, 1, 0);

            asiento(d, "1.1.01", "4.9.99", "50.02");
            assertThat(alarma(d)).as("sobra un centavo contando el camino").containsExactly(0, 1, 0, 1);
        });
    }

    @Test
    @DisplayName("cuadre: una comisión de 100 en custodia no avisa, y no tapa un faltante de 60")
    void laComisionNoTapaUnFaltante() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "2.1.01", "4.1.01", "87.00");
            asiento(d, "2.1.01", "2.2.01", "13.00");
            assertThat(alarma(d)).as("lo cobrado sigue en custodia").containsExactly(0, 0, 0, 0);

            asiento(d, "4.9.99", "1.1.01", "60.00");
            assertThat(alarma(d))
                    .as("alcanza para los clientes, pero faltan 60")
                    .containsExactly(1, 0, 1, 0);
        });
    }

    @Test
    @DisplayName("cuadre: una comisión devengada no se espera en custodia hasta que se cobra")
    void devengadaSinCobrar() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "1.2.01", "4.1.01", "100.00");
            assertThat(alarma(d)).as("devengada").containsExactly(0, 0, 0, 0);

            asiento(d, "2.1.01", "1.2.01", "100.00");
            assertThat(alarma(d)).as("cobrada").containsExactly(0, 0, 0, 0);
        });
    }

    @Test
    @DisplayName("cuadre: comisiones sin cobrar cuyo ingreso ya se llevó a otra cuenta no tapan un faltante")
    void loRetenidoNoBajaDeCero() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "1.2.01", "4.1.01", "100.00");
            asiento(d, "4.1.01", "4.9.99", "100.00");
            assertThat(alarma(d)).containsExactly(0, 0, 0, 0);
            asiento(d, "4.9.99", "1.1.01", "50.00");
            assertThat(alarma(d)).as("se deben 1.000 y hay 950").containsExactly(1, 0, 1, 0);
        });
    }

    @Test
    @DisplayName("cuadre: lo que sale por una cuenta sin clasificar queda sin explicar")
    void cuentaSinClasificar() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "2.1.01", "4.9.99", "10.00");
            assertThat(alarma(d)).containsExactly(0, 1, 0, 1);
        });
    }

    @Test
    @DisplayName(
            "cuadre: el fondo de garantía en negativo no tapa el centavo que les falta a las personas, y dice qué cuenta es")
    void unNegativoNoCompensa() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "2.1.01", "1.1.01", "0.01");
            assertThat(alarma(d)).containsExactly(0, 0, 0, 0);

            asiento(d, "2.1.03", "1.1.01", "0.01");
            assertThat(alarma(d)).as("se deben 999,99 y hay 999,98").containsExactly(1, 0, 1, 0);
            assertThat(enNegativo(d)).containsExactly(1, "2.1.03 BOB");

            asiento(d, "1.1.01", "4.9.99", "0.02");
            assertThat(alarma(d)).as("sobra un centavo: no falta plata").containsExactly(0, 1, 0, 1);
            assertThat(enNegativo(d)).as("y el negativo se sigue viendo").containsExactly(1, "2.1.03 BOB");
        });
    }

    @Test
    @DisplayName("cuadre: la custodia en negativo empeora el faltante, y el negativo de una moneda no toca a la otra")
    void custodiaEnNegativoYDosMonedas() {
        desdeCero(d -> {
            asiento(d, "4.9.99", "1.1.01", "10.00");
            assertThat(alarma(d)).as("custodia en -10 y no se debe nada").containsExactly(1, 0, 1, 0);
            assertThat(enNegativo(d)).as("la custodia no es ajena").containsExactly(0, null);
            asiento(d, "1.1.01", "4.9.99", "10.00");

            // El saldo se pone a mano: con el plan de hoy, una cuenta en dolares no se puede asentar contra estas.
            d.execute(
                    "UPDATE nucleo_financiero.cuenta_contable SET moneda = 'USD', saldo = -5 WHERE codigo = '2.1.03'");
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            assertThat(alarma(d))
                    .as("bolivianos cuadra; en dólares no se debe nada")
                    .containsExactly(0, 0, 0, 0);
            assertThat(enNegativo(d)).containsExactly(1, "2.1.03 USD");

            asiento(d, "4.9.99", "1.1.01", "0.01");
            assertThat(alarma(d)).as("falta en bolivianos, una sola moneda").containsExactly(1, 0, 1, 0);
        });
    }

    @Test
    @DisplayName("rechaza a quien no es la alarma, y la alarma no puede leer las cuentas")
    void soloLaAlarma() {
        assertThatThrownBy(() -> DSL.using(ComoElServicio.conRol("svc_nucleo_financiero"), SQLDialect.POSTGRES)
                        .fetch(CONSULTA))
                .hasMessageContaining("permission denied for function");
        assertThatThrownBy(() -> desdeCero(d -> {
                    d.execute("SET LOCAL ROLE rol_alarmas");
                    d.fetch("SELECT saldo FROM nucleo_financiero.cuenta_contable");
                }))
                .hasMessageContaining("permission denied");
    }
}
