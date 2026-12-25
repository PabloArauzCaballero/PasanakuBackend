package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.IndicadoresDeTesoreria;
import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import bo.aportaya.plataforma.mensajeria.MinimosDeIndicadores;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tableros · H1.S3.M1 — los saldos de Tesoreria contra una consulta directa al mayor. Los asientos son sinteticos y de 1901:
 * el contenedor se comparte, y antes de esa fecha no hay nada.
 */
class CUIndicadoresDeTesoreriaTest extends BaseDeAportes {

    private final IndicadoresDeTesoreria calculador = new IndicadoresDeTesoreria(
            new SaldosDelMayorRepositorio(),
            new MinimosDeIndicadores(
                    Map.of("DINERO_DE_CLIENTES", 5, "DINERO_EN_CUSTODIA", 5, "COBERTURA_DE_CUSTODIA", 5)),
            Reloj.delSistema());

    @BeforeEach
    void cuentas() {
        for (String[] c : new String[][] {
            {"1.1.01", "ACTIVO", "DEUDORA"}, {"2.1.01", "PASIVO", "ACREEDORA"}, {"2.1.02", "PASIVO", "ACREEDORA"}
        }) {
            if (contar("SELECT count(*) FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", c[0]) == 0) {
                contable.cuentaDeMovimiento(c[0], c[1], c[2]);
            }
        }
    }

    private UUID asiento(String fecha, String debe, String haber, String monto, UUID reversaA) {
        return asiento(fecha, debe, haber, monto, reversaA, UUID.randomUUID());
    }

    private UUID asiento(String fecha, String debe, String haber, String monto, UUID reversaA, UUID origen) {
        UUID id = UUID.randomUUID();
        transaccion.executeWithoutResult(t -> {
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                           (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    VALUES (?, CAST(? AS timestamptz), 'Prueba de tablero', 'AJUSTE', ?, ?, ?)
                    """,
                    id,
                    fecha + " 12:00:00-04",
                    origen,
                    reversaA == null ? "CONFIRMADO" : "REVERSADO",
                    reversaA);
            linea(id, debe, monto, "0.00");
            linea(id, haber, "0.00", monto);
        });
        return id;
    }

    private void linea(UUID asiento, String cuenta, String debe, String haber) {
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.movimiento_contable
                       (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                SELECT gen_random_uuid(), ?, id, CAST(? AS numeric), CAST(? AS numeric), 'BOB', 'Prueba de tablero'
                  FROM nucleo_financiero.cuenta_contable WHERE codigo = ?
                """,
                asiento,
                debe,
                haber,
                cuenta);
    }

    private List<Calculado> calcular(String periodo) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))));
    }

    private static BigDecimal valor(List<Calculado> calculados, String codigo) {
        return calculados.stream()
                .map(Calculado::indicador)
                .filter(i -> i.codigo().equals(codigo) && i.moneda() != Moneda.USD)
                .findFirst()
                .orElseThrow()
                .valor();
    }

    @Test
    @DisplayName("cuadre: los saldos al cierre son los del mayor, el contra-asiento resta y el día anterior no cambia")
    void saldosAlCierre() {
        asiento("1901-03-01", "1.1.01", "2.1.01", "100.00", null);
        asiento("1901-03-02", "2.1.01", "2.1.02", "40.00", null);
        UUID devuelto = asiento("1901-03-02", "1.1.01", "2.1.01", "25.50", null);
        asiento("1901-03-03", "2.1.01", "1.1.01", "25.50", devuelto);

        var dos = calcular("1901-03-02");
        assertThat(valor(dos, "DINERO_DE_CLIENTES")).isEqualByComparingTo("125.50");
        assertThat(valor(dos, "DINERO_EN_CUSTODIA")).isEqualByComparingTo("125.50");

        var tres = calcular("1901-03-03");
        assertThat(valor(tres, "DINERO_DE_CLIENTES")).isEqualByComparingTo("100.00");
        assertThat(valor(tres, "DINERO_EN_CUSTODIA")).isEqualByComparingTo("100.00");
        assertThat(valor(tres, "COBERTURA_DE_CUSTODIA")).isEqualByComparingTo("1");
        assertThat(valor(calcular("1901-03"), "DINERO_DE_CLIENTES")).isEqualByComparingTo("100.00");
        // La misma cuenta, directa sobre el mayor y sin pasar por el calculador.
        assertThat(dsl.fetchSingle(
                                """
                                SELECT SUM(m.haber) - SUM(m.debe) FROM nucleo_financiero.movimiento_contable m
                                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                                 WHERE c.codigo LIKE '2.1.0%' AND a.fecha < TIMESTAMPTZ '1901-03-04 00:00:00-04'
                                """)
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("límite: antes del primer asiento no hay saldo ni cobertura (SIN_DATOS), y nunca un cero")
    void sinDatos() {
        var c = calcular("1900-01-01");

        assertThat(c)
                .filteredOn(x -> x.indicador().codigo().startsWith("DINERO"))
                .hasSize(4)
                .allSatisfy(x -> {
                    assertThat(x.indicador().valor()).isNull();
                    assertThat(x.indicador().motivo()).isEqualTo(Motivo.SIN_DATOS);
                });
        assertThat(valor(c, "COBERTURA_DE_CUSTODIA")).isNull();
        assertThat(valor(c, "DIFERENCIAS_CON_PROVEEDOR")).as("cero real").isEqualByComparingTo("0");
        assertThat(valor(c, "RETIROS_PENDIENTES"))
                .as("una foto no se inventa hacia atras")
                .isNull();
    }

    @Test
    @DisplayName("ayer: los retiros pendientes son los que la tabla dice, y las diferencias, las detectadas en el día")
    void loQueEspera() {
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.discrepancia_proveedor
                    (referencia_tipo, referencia_id, tipo, detalle, huella, correlacion_id, detectada_en)
                VALUES ('ORDEN_RECARGA', gen_random_uuid(), 'MONTO_DISTINTO', 'sintetico', ?, gen_random_uuid(),
                        TIMESTAMPTZ '1901-05-05 23:30:00-04')
                """,
                UUID.randomUUID().toString());
        assertThat(valor(calcular("1901-05-05"), "DIFERENCIAS_CON_PROVEEDOR")).isEqualByComparingTo("1");
        assertThat(valor(calcular("1901-05-06"), "DIFERENCIAS_CON_PROVEEDOR")).isEqualByComparingTo("0");

        int pendientes = contar("SELECT count(*) FROM nucleo_financiero.orden_retiro"
                + " WHERE estado IN ('PENDIENTE', 'AUTORIZADA', 'EN_PROCESO')");
        String ayer = Reloj.delSistema().hoy().minusDays(1).toString();
        assertThat(valor(calcular(ayer), "RETIROS_PENDIENTES")).isEqualByComparingTo(BigDecimal.valueOf(pendientes));
    }

    private long personas(List<Calculado> calculados, String codigo) {
        return calculados.stream()
                .filter(c ->
                        c.indicador().codigo().equals(codigo) && c.indicador().moneda() != Moneda.USD)
                .findFirst()
                .orElseThrow()
                .personas()
                .total();
    }

    @Test
    @DisplayName("privacidad: cuenta a quien cambió ese saldo; un traspaso interno no, y la cobertura toma el menor")
    void personas() {
        UUID recarga =
                procesar(cobrado(aporte("1000.00"), "100.00")).transaccionId().orElseThrow();
        UUID traspaso =
                procesar(cobrado(aporte("1000.00"), "50.00")).transaccionId().orElseThrow();
        asiento("1901-07-01", "1.1.01", "2.1.01", "100.00", null, recarga);
        asiento("1901-07-02", "2.1.01", "2.1.02", "50.00", null, traspaso);

        var uno = calcular("1901-07-01");
        assertThat(personas(uno, "DINERO_DE_CLIENTES")).isEqualTo(1);
        assertThat(personas(uno, "DINERO_EN_CUSTODIA")).isEqualTo(1);
        assertThat(personas(uno, "COBERTURA_DE_CUSTODIA")).isEqualTo(1);

        var dos = calcular("1901-07-02");
        assertThat(personas(dos, "DINERO_DE_CLIENTES")).isZero();
        assertThat(personas(dos, "COBERTURA_DE_CUSTODIA")).isZero();
        assertThat(dos)
                .filteredOn(c -> c.indicador().codigo().equals("COBERTURA_DE_CUSTODIA"))
                .singleElement()
                .satisfies(c -> assertThat(c.personas().deImportes()).isTrue());
    }
}
