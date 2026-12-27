package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tableros · H1.S3.M1 — los saldos de Tesoreria contra una consulta directa al mayor. Los asientos son sinteticos y de 1890 a 1902:
 * el contenedor se comparte, y antes de esa fecha no hay nada.
 */
class CUIndicadoresDeTesoreriaTest extends BaseDeIndicadoresDeTesoreria {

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
                .hasSize(8)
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

        int pendientes = contar(
                """
                SELECT count(*) FROM nucleo_financiero.orden_retiro
                 WHERE estado IN ('PENDIENTE', 'AUTORIZADA', 'EN_PROCESO')
                """);
        String ayer = Reloj.delSistema().hoy().minusDays(1).toString();
        assertThat(valor(calcular(ayer), "RETIROS_PENDIENTES")).isEqualByComparingTo(BigDecimal.valueOf(pendientes));
    }

    @Test
    @DisplayName("privacidad: los saldos y la cobertura van solo para quien ve el libro; las cantidades, para todos")
    void soloParaElLibro() {
        asiento("1901-07-01", "1.1.01", "2.1.01", "100.00", null);

        assertThat(calcular("1901-07-01"))
                .filteredOn(Calculado::soloLibro)
                .extracting(c -> c.indicador().codigo())
                .containsOnly(
                        "DINERO_DE_CLIENTES",
                        "DINERO_EN_CUSTODIA",
                        "DINERO_POR_LIQUIDAR",
                        "DINERO_DE_NEGOCIOS",
                        "COMISIONES_RETENIDAS",
                        "DEUDA_AL_FONDO",
                        "DIAS_EN_CAMINO",
                        "NEGATIVO_PERSONAS",
                        "NEGATIVO_GRUPOS",
                        "NEGATIVO_FONDO",
                        "NEGATIVO_SIN_IDENTIFICAR",
                        "NEGATIVO_NEGOCIOS",
                        "ENTREGADO_A_PARTICIPANTES",
                        "DIFERENCIA_DE_CUSTODIA",
                        "DIFERENCIA_CON_LO_EN_CAMINO",
                        "COBERTURA_DE_CUSTODIA",
                        "COBERTURA_CON_LO_EN_CAMINO")
                .hasSize(31);
        assertThat(calcular("1900-01-01"))
                .as("sin deuda tampoco se les dice a las áreas por qué no hay cobertura")
                .filteredOn(c -> c.indicador().codigo().startsWith("COBERTURA"))
                .hasSize(2)
                .allMatch(Calculado::soloLibro);
    }

    /** El asiento de CU-23 (o su contra-asiento): del grupo salen 500, 430 a quien le toca, 50 al fondo y 20 de otra deduccion. */
    private UUID entrega(String fecha, UUID reversaA) {
        UUID id = UUID.randomUUID();
        boolean alReves = reversaA != null;
        transaccion.executeWithoutResult(t -> {
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                           (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    VALUES (?, CAST(? AS timestamptz), 'Prueba de tablero', 'ENTREGA', gen_random_uuid(), ?, ?)
                    """,
                    id,
                    fecha + " 12:00:00-04",
                    alReves ? "REVERSADO" : "CONFIRMADO",
                    reversaA);
            for (String[] l : new String[][] {
                {"2.1.02", "500.00", "0.00"},
                {"1.1.01", "0.00", "430.00"},
                {"2.1.03", "0.00", "50.00"},
                {"2.1.01", "0.00", "20.00"}
            }) {
                linea(id, l[0], alReves ? l[2] : l[1], alReves ? l[1] : l[2]);
            }
        });
        return id;
    }

    @Test
    @DisplayName("entregado: cuenta lo que salió a quien le toca, sin ninguna deducción; un reverso resta en su día")
    void entregadoAParticipantes() {
        UUID una = entrega("1902-04-01", null);
        entrega("1902-04-01", null);
        entrega("1902-04-09", una);

        assertThat(valor(calcular("1902-04-01"), "ENTREGADO_A_PARTICIPANTES")).isEqualByComparingTo("860.00");
        assertThat(valor(calcular("1902-04-09"), "ENTREGADO_A_PARTICIPANTES")).isEqualByComparingTo("-430.00");
        assertThat(valor(calcular("1902-04"), "ENTREGADO_A_PARTICIPANTES")).isEqualByComparingTo("430.00");
        assertThat(valor(calcular("1902-05"), "ENTREGADO_A_PARTICIPANTES"))
                .as("sin entregas no hay valor")
                .isNull();
    }
}
