package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.infraestructura.IndicadoresDeGarantiaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · H4.S1.M2 — impagos cubiertos, recuperado, recuperacion acumulada y cobertura del fondo. */
class CUIndicadoresDeGarantiaTest extends BaseDeIndicadoresDeGarantia {

    @Test
    @DisplayName("cuadre: una cobertura aplicada de Bs 500 suma 500 y un caso a los impagos cubiertos del día")
    void cubiertoSuma() {
        var antes = cubiertoHoy();

        cubrir("5000.00", true);

        var despues = cubiertoHoy();
        assertThat(despues.total().subtract(antes.total())).isEqualByComparingTo("500.00");
        assertThat(despues.casos() - antes.casos()).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: con coberturas, la recuperación y la cobertura del fondo viajan con numerador y denominador")
    void tasasConNumeradorYDenominador() {
        cubrir("5000.00", true);

        var calculados = calcular(hoy().toString());

        assertThat(calculados)
                .extracting(c -> c.indicador().codigo())
                .containsExactly(
                        "IMPAGOS_CUBIERTOS",
                        "PENDIENTES_COBRADOS_RECUPERADO",
                        "RECUPERACION_CUBIERTO",
                        "COBERTURA_FONDO");
        var recuperacion = calculados.get(2).indicador();
        assertThat(recuperacion.denominador()).isGreaterThan(BigDecimal.ZERO);
        assertThat(recuperacion.valor()).isNotNull();
        var cobertura = calculados.get(3).indicador();
        assertThat(cobertura.numerador()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(cobertura.denominador()).isNotNull();
    }

    @Test
    @DisplayName("límite: un período sin operaciones no tiene valor en ninguno (SIN_DATOS), nunca un cero")
    void sinDatos() {
        assertThat(calcular("2001-01-01"))
                .allSatisfy(c -> assertThat(c.indicador().valor()).isNull());
    }

    @Test
    @DisplayName("rechaza contar una cobertura RECHAZADA: el intento sin cobertura no suma a los impagos cubiertos")
    void rechazadaNoCuenta() {
        var antes = cubiertoHoy();

        cubrir("5000.00", false);

        assertThat(cubiertoHoy().total().subtract(antes.total())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("cuadre: con todo en USD, impagos cubiertos y recuperado del día viajan en USD, nunca en BOB")
    void unaSolaMonedaUsd() {
        LocalDate dia = LocalDate.of(2097, 3, 12);
        cubrirYRecuperarEn(Moneda.USD, "70.00", "20.00", dia);

        var calculados = calcular(dia.toString());

        var cubiertos = calculados.get(0).indicador();
        assertThat(cubiertos.codigo()).isEqualTo("IMPAGOS_CUBIERTOS");
        assertThat(cubiertos.moneda()).isEqualTo(Moneda.USD);
        assertThat(cubiertos.valor()).isEqualByComparingTo("70.00");
        var recuperado = calculados.get(1).indicador();
        assertThat(recuperado.codigo()).isEqualTo("PENDIENTES_COBRADOS_RECUPERADO");
        assertThat(recuperado.moneda()).isEqualTo(Moneda.USD);
        assertThat(recuperado.valor()).isEqualByComparingTo("20.00");
    }

    @Test
    @DisplayName("cuadre: BOB y USD el mismo día no se suman: impagos, recuperado y las dos tasas quedan sin valor")
    void variasMonedasNoSeSuman() {
        LocalDate dia = LocalDate.of(2097, 3, 11);
        cubrirYRecuperarEn(Moneda.BOB, "500.00", "100.00", dia);
        cubrirYRecuperarEn(Moneda.USD, "70.00", "20.00", dia);

        var calculados = calcular(dia.toString());

        assertThat(calculados)
                .extracting(c -> c.indicador().codigo())
                .containsExactly(
                        "IMPAGOS_CUBIERTOS",
                        "PENDIENTES_COBRADOS_RECUPERADO",
                        "RECUPERACION_CUBIERTO",
                        "COBERTURA_FONDO");
        // 570 «en alguna moneda» no es un numero: ninguno se publica (null no es cero).
        assertThat(calculados).allSatisfy(c -> assertThat(c.indicador().valor()).isNull());
    }

    @Test
    @DisplayName("cuadre: el desglose por moneda del día suma cada moneda por separado, en la moneda de su fila")
    void desglosePorMoneda() {
        LocalDate dia = LocalDate.of(2097, 3, 13);
        cubrirYRecuperarEn(Moneda.BOB, "500.00", "100.00", dia);
        cubrirYRecuperarEn(Moneda.USD, "70.00", "20.00", dia);
        cubrirYRecuperarEn(Moneda.USD, "30.00", "5.00", dia);

        var cubierto =
                transaccion.execute(t -> new Datos(dsl).conContexto(sistema(), d -> repositorio.cubierto(d, dia, dia)));
        var recuperado = transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema(), d -> repositorio.recuperado(d, dia, dia)));

        assertThat(cubierto)
                .extracting(IndicadoresDeGarantiaRepositorio.Suma::moneda)
                .containsExactly(Moneda.BOB, Moneda.USD);
        assertThat(cubierto.get(0).total()).isEqualByComparingTo("500.00");
        assertThat(cubierto.get(0).casos()).isEqualTo(1);
        assertThat(cubierto.get(1).total()).isEqualByComparingTo("100.00");
        assertThat(cubierto.get(1).casos()).isEqualTo(2);
        assertThat(recuperado)
                .extracting(IndicadoresDeGarantiaRepositorio.Suma::moneda)
                .containsExactly(Moneda.BOB, Moneda.USD);
        assertThat(recuperado.get(0).total()).isEqualByComparingTo("100.00");
        assertThat(recuperado.get(1).total()).isEqualByComparingTo("25.00");
    }
}
