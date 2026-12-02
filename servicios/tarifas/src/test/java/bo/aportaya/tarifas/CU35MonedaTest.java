package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.EntradaLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.SalidaLiquidacion;
import bo.aportaya.tarifas.aplicacion.MonedaQueNoCoincide;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-35 · la moneda del cierre mensual (EJEC-7b, B-10, regla 91.1.2), contra la base real.
 *
 * <p>El consolidado sumaba devengos, cobros y costos de cualquier moneda: un mes con BOB y USD daba un total que
 * no es de ninguna. Ahora el mes con una sola moneda la guarda en {@code liquidacion_ingresos.moneda} y la
 * devuelve; el que trae mas de una se rechaza con AP-CU35-06 sin escribir nada. Corre en BOB y en USD para que una
 * moneda fija en el codigo falle.
 *
 * <p>Periodos propios ({@code 2200-nn}): los devengos son append-only y no se limpian entre pruebas.
 */
class CU35MonedaTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private String periodoDe(int indice) {
        return "22%02d-%02d".formatted(indice / 12, indice % 12 + 1);
    }

    /** Devenga y cobra `cuantos` por 18.00 en la moneda dada. Devuelve lo cobrado. */
    private BigDecimal cobrados(String periodo, int cuantos, String moneda) {
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto(), moneda);
        UUID hecho = fixtura.hechoGenerador("ENTREGA-" + corto());
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                false,
                false);
        fixtura.activar(tarifario);
        for (int i = 0; i < cuantos; i++) {
            facturacion.devengoCobrado(concepto, tarifario, fixtura.usuario(), "18.00", periodo, moneda);
        }
        return new BigDecimal("18.00").multiply(BigDecimal.valueOf(cuantos));
    }

    /** Un costo de proveedor del periodo; {@code proveedor_id} tiene FK a {@code aportes.proveedor_pago}. */
    private void costoDeProveedor(String periodo, String total, String moneda) {
        UUID proveedor = UUID.randomUUID();
        dslFixtura.execute(
                """
                insert into aportes.proveedor_pago
                  (id, codigo, nombre, tipo, url_base, referencia_credenciales, comision_fija, comision_porcentual,
                   soporta_webhook, soporta_consulta_estado, activo, prioridad)
                values (?, ?, 'sintetico', 'PASARELA', 'https://pasarela.test', 'vault://x', 0, 0, false, false, true, 99)
                """,
                proveedor,
                "C" + proveedor.toString().substring(0, 8));
        dslFixtura.execute(
                """
                insert into tarifas.costo_proveedor_operacion (proveedor_id, tipo_operacion, costo_total, moneda, periodo)
                values (?, 'COBRO_QR', ?::numeric, ?, ?)
                """,
                proveedor,
                total,
                moneda,
                periodo);
    }

    private int liquidacionesDe(String periodo) {
        return contar("SELECT count(*)::int FROM tarifas.liquidacion_ingresos WHERE periodo = ?", periodo);
    }

    /** Los dos eventos del cierre (cerrada y descuadrada) cuelgan del periodo o de la liquidacion. */
    private int eventosDelPeriodo(String periodo) {
        return contar(
                "SELECT count(*)::int FROM tarifas.evento_dominio WHERE agregado_id = ? OR payload->>'periodo' = ?",
                UUID.nameUUIDFromBytes(periodo.getBytes(StandardCharsets.UTF_8)),
                periodo);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"BOB", "USD"})
    @DisplayName(
            "Dado un mes con devengos cobrados en una sola moneda · Cuando se cierra la liquidación · Entonces la liquidación guarda y devuelve esa moneda")
    void unaSolaMoneda(String moneda) {
        String periodo = periodoDe("BOB".equals(moneda) ? 1 : 2);
        BigDecimal cobrado = cobrados(periodo, 2, moneda);
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        SalidaLiquidacion salida = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, cobrado, moneda), ctx));

        assertThat(salida.moneda()).isEqualTo(moneda);
        assertThat(salida.totalCobrado()).isEqualByComparingTo(cobrado);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.liquidacion_ingresos WHERE periodo = ? AND moneda = ?",
                        periodo,
                        moneda))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM tarifas.evento_dominio
                         WHERE tipo = 'tarifas.liquidacion_cerrada' AND agregado_id = ? AND payload->>'moneda' = ?
                        """,
                        salida.liquidacionId(),
                        moneda))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un mes con devengos cobrados en BOB y en USD · Cuando se intenta cerrar la liquidación · Entonces el cierre se rechaza con AP-CU35-06 y no se escribe nada")
    void dosMonedasEnLosDevengos() {
        String periodo = periodoDe(3);
        BigDecimal enBolivianos = cobrados(periodo, 1, "BOB");
        cobrados(periodo, 1, "USD");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(
                        t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enBolivianos), ctx)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU35-06"))
                .hasMessageContaining("mas de una moneda");

        assertThat(liquidacionesDe(periodo)).isZero();
        assertThat(eventosDelPeriodo(periodo)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un mes rechazado con AP-CU35-06 · Cuando se reintenta el mismo cierre · Entonces se vuelve a rechazar informando el periodo y las monedas encontradas, porque el mes no quedó cerrado")
    void rechazoQueNoCierraElMes() {
        // R7-22: el rechazo falla cerrado y no consume nada. No hay clave de idempotencia en esta operacion (la clave
        // natural es el periodo, AP-CU35-04): si el rechazo dejara una fila, el reintento devolveria «ya existia».
        String periodo = periodoDe(9);
        BigDecimal enDolares = cobrados(periodo, 1, "USD");
        cobrados(periodo, 1, "BOB");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        for (int intento = 1; intento <= 2; intento++) {
            assertThatThrownBy(() -> transaccion.execute(
                            t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enDolares), ctx)))
                    .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                        assertThat(e.codigo().valor()).isEqualTo("AP-CU35-06");
                        assertThat(e.detalle())
                                .containsEntry("periodo", periodo)
                                .containsEntry("monedas", java.util.List.of("BOB", "USD"));
                    })
                    .hasMessageContaining("(BOB, USD)");
            assertThat(liquidacionesDe(periodo)).as("intento %d", intento).isZero();
            assertThat(eventosDelPeriodo(periodo)).as("intento %d", intento).isZero();
        }
    }

    @Test
    @DisplayName(
            "Dado un mes con devengos en BOB y un costo de proveedor en USD · Cuando se intenta cerrar la liquidación · Entonces el cierre se rechaza con AP-CU35-06 y no se escribe nada")
    void costoDeProveedorEnOtraMoneda() {
        // El costo de proveedores resta del ingreso neto: sumarlo en otra moneda tambien mezcla.
        String periodo = periodoDe(4);
        BigDecimal cobrado = cobrados(periodo, 1, "BOB");
        costoDeProveedor(periodo, "0.50", "USD");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(
                        t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, cobrado), ctx)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU35-06"));

        assertThat(liquidacionesDe(periodo)).isZero();
        assertThat(eventosDelPeriodo(periodo)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un mes sin movimientos · Cuando se cierra la liquidación · Entonces se cierra en cero y sin moneda")
    void mesVacio() {
        String periodo = periodoDe(5);
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        SalidaLiquidacion salida = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, new BigDecimal("0.00")), ctx));

        assertThat(salida.moneda()).isNull();
        assertThat(salida.totalCobrado()).isEqualByComparingTo("0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.liquidacion_ingresos WHERE periodo = ? AND moneda IS NULL",
                        periodo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un mes con devengos cobrados en USD · Cuando se cierra con el saldo del mayor en BOB · Entonces se rechaza la moneda del saldo y el mes queda abierto")
    void saldoEnOtraMoneda() {
        String periodo = periodoDe(6);
        BigDecimal cobrado = cobrados(periodo, 1, "USD");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        // El mismo numero en otra moneda no cuadra nada: compararlo seria cerrar el mes con un cuadre falso.
        assertThatThrownBy(() -> transaccion.execute(
                        t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, cobrado, "BOB"), ctx)))
                .isInstanceOfSatisfying(
                        MonedaQueNoCoincide.class, e -> assertThat(e.campo()).isEqualTo("moneda"))
                .hasMessageContaining("USD");

        assertThat(liquidacionesDe(periodo)).isZero();
        assertThat(eventosDelPeriodo(periodo)).isZero();
    }

    @Test
    @DisplayName(
            "Dada una liquidación ya cerrada en USD · Cuando se reintenta el cierre · Entonces se devuelve la existente con su moneda USD")
    void reintentoDevuelveLaMoneda() {
        String periodo = periodoDe(7);
        BigDecimal cobrado = cobrados(periodo, 1, "USD");
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        var primera =
                transaccion.execute(t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, cobrado), ctx));

        var segunda =
                transaccion.execute(t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, cobrado), ctx));

        assertThat(segunda.yaExistia()).isTrue();
        assertThat(segunda.liquidacionId()).isEqualTo(primera.liquidacionId());
        assertThat(segunda.moneda()).isEqualTo("USD");
    }

    @Test
    @DisplayName(
            "Dada una liquidación cerrada antes de que existiera la moneda · Cuando se reintenta el cierre · Entonces se devuelve la existente sin moneda, sin inventarla")
    void filaViejaSinMoneda() {
        String periodo = periodoDe(8);
        dslFixtura.execute(
                """
                INSERT INTO tarifas.liquidacion_ingresos
                    (id, periodo, fecha_inicio, fecha_fin, total_devengado, total_cobrado,
                     total_exonerado, total_devuelto, total_incobrable, total_impuestos,
                     total_costo_proveedores, cantidad_operaciones, estado)
                VALUES (gen_random_uuid(), ?, current_date, current_date, 18, 18, 0, 0, 0, 0, 0, 1, 'CERRADA')
                """,
                periodo);
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        var salida = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, new BigDecimal("18.00"), "USD"), ctx));

        assertThat(salida.yaExistia()).isTrue();
        assertThat(salida.moneda()).isNull();
    }
}
