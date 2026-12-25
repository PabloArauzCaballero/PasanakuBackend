package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Cada hecho contable que hoy se asienta, solo y con la funcion real de la alarma: ninguno puede dejar algo sin explicar cuando se
 * cuenta lo que va en camino. Las lineas son las que arma cada servicio, con la clase que las arma al lado.
 */
class CU24HechosEnCustodiaTest extends BaseDeCustodia {

    static Stream<Arguments> hechos() {
        return Stream.of(
                hecho("recarga (AsientoEspejoDeRecarga)", "D 1.1.01 100", "H 2.1.01 100"),
                hecho("retiro con costo (ResolucionDeRetiro)", "D 2.1.01 100", "H 1.1.01 98", "H 4.1.01 2"),
                hecho("aporte cobrado (ConsumoDeAportes)", "D 2.1.01 100", "H 2.1.02 100"),
                hecho("aporte al fondo (AporteAlFondo)", "D 1.1.02 5", "H 2.1.03 5"),
                hecho("entrega con reposición (AsientoDeEntrega)", "D 2.1.02 100", "H 1.1.01 90", "H 2.1.03 10"),
                hecho(
                        "cobertura (AsientosDeLaCobertura)",
                        "D 2.1.03 100",
                        "H 2.1.02 100",
                        "D 1.2.02 100",
                        "H 2.1.03 100"),
                hecho("pago del moroso (AsientosDeLaCobertura)", "D 1.1.02 105", "H 1.2.02 105"),
                hecho("recargo por mora (RecargoPorMora)", "D 1.2.02 5", "H 2.1.03 5"),
                hecho("recargo anulado (RecargoPorMora)", "D 2.1.03 5", "H 1.2.02 5"),
                hecho("castigo (CierreDelCiclo)", "D 2.1.03 100", "H 1.2.02 100"),
                hecho("cierre del fondo hacia afuera (CierreDelCiclo)", "D 2.1.03 100", "H 1.1.02 100"),
                hecho("cierre del fondo a la billetera (AsientoDeDevolucionDelFondo)", "D 2.1.03 100", "H 2.1.01 100"),
                hecho("comisión devengada (AsientoDeComision)", "D 1.2.01 100", "H 4.1.01 87", "H 2.2.01 13"),
                hecho("comisión devuelta (ConsumoDeComisionDevuelta)", "H 1.2.01 100", "D 4.1.01 87", "D 2.2.01 13"),
                hecho(
                        "pago a un negocio (CU13PagarAlAliado, PagarANegocioPorQr)",
                        "D 2.1.01 120",
                        "H 2.3.02 115",
                        "H 4.1.01 5"),
                hecho("retiro del negocio (CU149RetirarSaldoDelSocio)", "D 2.3.02 115", "H 1.1.01 115"),
                hecho("reembolso de un aporte (ConsumoDeReembolsos)", "D 2.1.02 100", "H 2.1.01 100"),
                hecho("depreciación (erp)", "D 5.3.01 10", "H 1.3.51 10"),
                hecho("factura de un proveedor (erp)", "D 5.3.02 10", "H 2.3.01 10"));
    }

    private static Arguments hecho(String nombre, String... lineas) {
        return Arguments.of(nombre, lineas);
    }

    private static final String[][] DE_LA_EMPRESA = {
        {"5.3.01", "EGRESO", "DEUDORA"},
        {"5.3.02", "EGRESO", "DEUDORA"},
        {"1.3.51", "ACTIVO", "ACREEDORA"},
        {"2.3.01", "PASIVO", "ACREEDORA"}
    };

    @ParameterizedTest(name = "{0}")
    @MethodSource("hechos")
    @DisplayName("cuadre: ningún hecho contable de hoy deja plata sin explicar en custodia, ni al deshacerse")
    void cadaHechoSolo(String nombre, String[] lineas) {
        desdeCero(d -> {
            enCero(d, DE_LA_EMPRESA);
            // Con saldos previos: una entrega sola dejaria a los grupos en negativo, que es otro aviso.
            for (String ajena : new String[] {"2.1.01", "2.1.02", "2.1.03", "2.1.04", "2.3.02"}) {
                asiento(d, "1.1.01", ajena, "1000.00");
            }
            asiento(d, lineas);
            assertThat(alarma(d).subList(2, 4)).as(nombre).containsExactly(0, 0);

            asiento(
                    d,
                    Stream.of(lineas)
                            .map(l -> (l.charAt(0) == 'D' ? 'H' : 'D') + l.substring(1))
                            .toArray(String[]::new));
            assertThat(alarma(d)).as("deshecho: %s", nombre).containsExactly(0, 0, 0, 0);
        });
    }

    @Test
    @DisplayName(
            "cuadre: recargo, cobertura, entrega y pago o castigo del moroso no avisan, y un faltante en el medio sí")
    void laSecuenciaDelMoroso() {
        desdeCero(d -> {
            asiento(d, "D 1.1.01 1000", "H 2.1.01 1000");
            asiento(d, "D 1.1.01 200", "H 2.1.03 200");
            asiento(d, "D 2.1.01 300", "H 2.1.02 300");
            sinAviso(d, "recargo", "D 1.2.02 5", "H 2.1.03 5");
            sinAviso(d, "cobertura", "D 2.1.03 100", "H 2.1.02 100", "D 1.2.02 100", "H 2.1.03 100");
            sinAviso(d, "entrega", "D 2.1.02 400", "H 1.1.01 400");

            asiento(d, "D 4.9.99 0.01", "H 1.1.01 0.01");
            assertThat(alarma(d).subList(2, 4)).as("un centavo de menos").containsExactly(1, 0);
            asiento(d, "D 1.1.01 0.01", "H 4.9.99 0.01");

            sinAviso(d, "paga una parte", "D 1.1.02 65", "H 1.2.02 65");
            assertThat(alarma(d).subList(0, 2))
                    .as("sin contar el camino, lo que pago falta para siempre: nadie lo pasa a la custodia")
                    .containsExactly(1, 0);
            sinAviso(d, "se castiga el resto", "D 2.1.03 40", "H 1.2.02 40");
        });
    }

    @Test
    @DisplayName(
            "cuadre: la deuda del moroso solo explica lo que le falta al fondo, no lo que les falta a las personas")
    void laDeudaNoTapaOtroFaltante() {
        desdeCero(d -> {
            asiento(d, "D 1.1.01 1000", "H 2.1.01 1000");
            asiento(d, "D 2.1.01 300", "H 2.1.02 300");
            sinAviso(d, "recargo", "D 1.2.02 5", "H 2.1.03 5");
            asiento(d, "D 2.1.03 100", "H 2.1.02 100", "D 1.2.02 100", "H 2.1.03 100");
            asiento(d, "D 2.1.02 400", "H 1.1.01 400");
            assertThat(alarma(d))
                    .as("el fondo cubrio sin plata: se deben 700 y hay 600")
                    .containsExactly(1, 0, 1, 0);
            assertThat(enNegativo(d)).containsExactly(1, "2.1.03 BOB");
            sinAviso(d, "paga el moroso", "D 1.1.02 105", "H 1.2.02 105");
        });
        desdeCero(d -> {
            asiento(d, "D 1.1.01 1000", "H 2.1.01 1000");
            asiento(d, "D 1.1.01 200", "H 2.1.03 200");
            sinAviso(d, "cobertura", "D 2.1.03 100", "H 2.1.02 100", "D 1.2.02 100", "H 2.1.03 100");
            asiento(d, "D 2.1.03 150", "H 1.1.01 150");
            assertThat(alarma(d)).as("se deben 1.100 y hay 1.050").containsExactly(1, 0, 1, 0);
        });
    }

    private static void sinAviso(DSLContext d, String paso, String... lineas) {
        asiento(d, lineas);
        assertThat(alarma(d).subList(2, 4)).as(paso).containsExactly(0, 0);
    }
}
