package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.IndicadoresDeContabilidad;
import bo.aportaya.nucleofinanciero.infraestructura.CierreDiarioRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · los indicadores de Contabilidad de {@code nucleo-financiero}, cada uno contra la consulta directa. */
class CUIndicadoresDeContabilidadTest extends BaseDelLibro {

    private final IndicadoresDeContabilidad calculador = new IndicadoresDeContabilidad(
            new SaldosDelMayorRepositorio(), new ControlContableRepositorio(), new CierreDiarioRepositorio());

    @BeforeEach
    void cuentas() {
        for (String[] c : new String[][] {{"1.1.01", "ACTIVO", "DEUDORA"}, {"2.1.04", "PASIVO", "ACREEDORA"}}) {
            if (contar("SELECT count(*)::int FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", c[0]) == 0) {
                contable.cuentaDeMovimiento(c[0], c[1], c[2]);
            }
        }
    }

    @AfterEach
    void borrarCierres() {
        dslFixtura.execute("DELETE FROM nucleo_financiero.cierre_diario WHERE fecha < DATE '1900-01-01'");
    }

    private List<Calculado> calcular(String periodo) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))));
    }

    private static Calculado de(List<Calculado> c, String codigo) {
        return c.stream()
                .filter(k ->
                        k.indicador().codigo().equals(codigo) && k.indicador().moneda() != Moneda.USD)
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("cuadre: el saldo sin identificar es el de 2.1.04 en el mayor al cierre, y queda solo para el libro")
    void saldoSinIdentificar() {
        asiento("AJUSTE", UUID.randomUUID(), null, "", "1.1.01|30.10|0.00|BOB", "2.1.04|0.00|30.10|BOB");
        asiento("AJUSTE", UUID.randomUUID(), null, "", "2.1.04|10.00|0.00|BOB", "1.1.01|0.00|10.00|BOB");

        var c = de(calcular(DIA), "SALDO_SIN_IDENTIFICAR");

        var directo = dslFixtura.fetchOne(
                """
                SELECT SUM(m.haber - m.debe) FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id AND a.estado <> 'BORRADOR'
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id AND c.codigo = '2.1.04'
                 WHERE m.moneda = 'BOB' AND (a.fecha AT TIME ZONE 'America/La_Paz')::date <= ?::date
                """,
                DIA);
        assertThat(c.indicador().valor()).isEqualByComparingTo(directo.get(0, BigDecimal.class));
        assertThat(c.soloLibro()).isTrue();
        assertThat(c.reconstruible()).isTrue();
    }

    @Test
    @DisplayName("cuadre: las operaciones sin asiento son las de «por revisar» de CU-192; las sin regla, aparte")
    void sinAsiento() {
        UUID conAsiento = UUID.randomUUID();
        movimiento(
                "RECARGA",
                "ORDEN_RECARGA",
                conAsiento,
                "50.00",
                "BOB",
                asientoCuadrado("BILLETERA", conAsiento, "50.00"));
        movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "0.10", "BOB", null);
        movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "7.00", "USD", null);
        movimiento("INVERSION", "ORDEN_INVERSION", UUID.randomUUID(), "9.00", "BOB", null);

        var c = calcular(DIA);

        long porRevisar = 0;
        long sinRegla = 0;
        for (var g : libro("control" + PERIODO).json().path("porRevisar")) {
            if (g.path("situacion").asText().equals("SIN_REGLA_CONTABLE")) {
                sinRegla += g.path("cantidad").asLong();
            } else {
                porRevisar += g.path("cantidad").asLong();
            }
        }
        assertThat(de(c, "OPERACIONES_SIN_ASIENTO").indicador().valor())
                .isEqualByComparingTo("2")
                .isEqualByComparingTo(BigDecimal.valueOf(porRevisar));
        assertThat(de(c, "OPERACIONES_SIN_REGLA_CONTABLE").indicador().valor())
                .isEqualByComparingTo("1")
                .isEqualByComparingTo(BigDecimal.valueOf(sinRegla));
    }

    @Test
    @DisplayName("límite: sin movimientos no hay «0 sin asiento» (SIN_DATOS); con todo asentado, cero es real")
    void ceroYSinDatos() {
        var vacio = de(calcular("1840-03-02"), "OPERACIONES_SIN_ASIENTO");
        assertThat(vacio.indicador().valor()).isNull();
        assertThat(vacio.indicador().motivo()).isEqualTo(Motivo.SIN_DATOS);

        UUID origen = UUID.randomUUID();
        movimiento("RECARGA", "ORDEN_RECARGA", origen, "5.00", "BOB", asientoCuadrado("BILLETERA", origen, "5.00"));
        assertThat(de(calcular(DIA), "OPERACIONES_SIN_ASIENTO").indicador().valor())
                .isEqualByComparingTo("0");
    }

    private void cierre(String dia, boolean cuadrado, boolean reabierto) {
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cierre_diario (fecha, cuadrado, cerrado_por, cerrado_en, reabierto_en)
                VALUES (?::date, ?, ?, now(), CASE WHEN ? THEN now() END)
                """,
                dia,
                cuadrado,
                operador,
                reabierto);
    }

    @Test
    @DisplayName("cuadre: en junio de 1850 cuadraron 2 de 30 días; ni el descuadrado ni el reabierto cuentan")
    void cierresCuadrados() {
        cierre("1850-06-01", true, false);
        cierre("1850-06-02", true, false);
        cierre("1850-06-03", false, false);
        cierre("1850-06-04", true, true);

        var c = de(calcular("1850-06"), "CIERRES_CUADRADOS").indicador();

        var directo = dslFixtura.fetchOne(
                """
                SELECT count(*) FROM nucleo_financiero.cierre_diario
                 WHERE fecha BETWEEN DATE '1850-06-01' AND DATE '1850-06-30' AND cuadrado AND reabierto_en IS NULL
                """);
        assertThat(c.numerador()).isEqualByComparingTo(BigDecimal.valueOf(directo.get(0, Long.class)));
        assertThat(c.denominador()).isEqualByComparingTo("30");
        assertThat(c.valor()).isEqualByComparingTo("6.67");
    }

    @Test
    @DisplayName("inválido: antes del primer cierre de la historia no hay porcentaje, no un 0 %")
    void sinCierres() {
        var c = de(calcular("1840-06"), "CIERRES_CUADRADOS").indicador();

        assertThat(c.valor()).isNull();
        assertThat(c.motivo()).isEqualTo(Motivo.SIN_DATOS);
    }
}
