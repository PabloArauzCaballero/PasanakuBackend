package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.EntradaLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.SalidaLiquidacion;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-35 · la moneda del cierre mensual (EJEC-7b, B-10, regla 91.1.2), contra la base real.
 *
 * <p>El consolidado sumaba devengos, cobros y costos de cualquier moneda: un mes con BOB y USD daba un total que
 * no es de ninguna. Ahora el mes con una sola moneda la guarda en {@code liquidacion_ingresos.moneda} y la
 * devuelve; el que trae mas de una se liquida POR SEPARADO, una liquidacion por moneda y sin tipo de cambio (P-27 de
 * Pablo, 2026-12-02, que reemplaza el rechazo AP-CU35-06 de R7-22). Corre en BOB y en USD para que una moneda fija en
 * el codigo falle.
 *
 * <p>Periodos propios ({@code 2200-nn}): los devengos son append-only y no se limpian entre pruebas.
 */
class CU35MonedaTest extends BaseDeCU35Moneda {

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
            "Dado un mes con devengos, cobros y costos en BOB y en USD · Cuando contabilidad cierra el mes en cada moneda · Entonces quedan dos liquidaciones, cada una con los importes solo de su moneda y cuadrada contra el saldo del mayor en esa moneda")
    void dosMonedasDosLiquidaciones() {
        // P-27 (Pablo, 2026-12-02): el mes con dos monedas se liquida POR SEPARADO, una liquidacion por moneda y sin
        // tipo de cambio. Reemplaza el rechazo AP-CU35-06 de R7-22 para este caso.
        String periodo = periodoDe(3);
        BigDecimal enBolivianos = cobrados(periodo, 2, "BOB");
        BigDecimal enDolares = cobrados(periodo, 1, "USD");
        costoDeProveedor(periodo, "0.40", "BOB");
        costoDeProveedor(periodo, "0.25", "USD");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        SalidaLiquidacion bob = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enBolivianos, "BOB"), ctx));
        SalidaLiquidacion usd = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enDolares, "USD"), ctx));

        assertThat(bob.moneda()).isEqualTo("BOB");
        assertThat(bob.totalCobrado()).isEqualByComparingTo("36.00");
        assertThat(bob.consolidado().costoProveedores()).isEqualByComparingTo("0.40");
        assertThat(usd.moneda()).isEqualTo("USD");
        assertThat(usd.totalCobrado()).isEqualByComparingTo("18.00");
        assertThat(usd.consolidado().costoProveedores()).isEqualByComparingTo("0.25");
        assertThat(bob.liquidacionId()).isNotEqualTo(usd.liquidacionId());
        assertThat(filasDe(periodo))
                .containsExactly("BOB cobrado=36.00 costo=0.40 neto=35.60", "USD cobrado=18.00 costo=0.25 neto=17.75");
        assertThat(cerradasEn(periodo, "BOB")).isEqualTo(1);
        assertThat(cerradasEn(periodo, "USD")).isEqualTo(1);
        System.out.println("P-27 liquidaciones de " + periodo + ": " + filasDe(periodo));
    }

    @Test
    @DisplayName(
            "Dado un mes con BOB y USD · Cuando se cierra la liquidación en BOB con un saldo del mayor que suma las dos monedas · Entonces el cierre se rechaza con AP-CU35-03 porque cada moneda cuadra contra su propio saldo")
    void cadaMonedaCuadraContraSuSaldo() {
        String periodo = periodoDe(10);
        BigDecimal enBolivianos = cobrados(periodo, 1, "BOB");
        BigDecimal enDolares = cobrados(periodo, 1, "USD");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(t -> liquidacionCU.cerrar(
                        new EntradaLiquidacion(periodo, 0, 0, enBolivianos.add(enDolares), "BOB"), ctx)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU35-03"));

        assertThat(liquidacionesDe(periodo)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un mes con dos monedas · Cuando se pide el cierre sin decir la moneda · Entonces se rechaza con AP-CU35-06 informando el periodo y las monedas, sin escribir nada, y el mismo pedido con la moneda lo cierra")
    void sinMonedaEnUnMesConDos() {
        // Inválido: el saldo del mayor llega sin moneda y el mes tiene dos; no hay UN saldo contra el cual cuadrar,
        // asi que no se elige una moneda por el operador. No es un mes que nunca se liquida: se pide cada moneda.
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
                                .containsEntry("monedas", List.of("BOB", "USD"));
                    })
                    .hasMessageContaining("(BOB, USD)")
                    .hasMessageContaining("una liquidacion por moneda");
            assertThat(liquidacionesDe(periodo)).as("intento %d", intento).isZero();
            assertThat(eventosDelPeriodo(periodo)).as("intento %d", intento).isZero();
        }

        var usd = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enDolares, "USD"), ctx));
        assertThat(usd.moneda()).isEqualTo("USD");
        assertThat(usd.totalCobrado()).isEqualByComparingTo(enDolares);
    }

    @Test
    @DisplayName(
            "Dado un mes con devengos en BOB y un costo de proveedor en USD de cero · Cuando se cierra cada moneda · Entonces la liquidación en USD queda en cero y la de BOB no se ve afectada")
    void monedaConImporteCero() {
        String periodo = periodoDe(4);
        BigDecimal cobrado = cobrados(periodo, 1, "BOB");
        costoDeProveedor(periodo, "0.00", "USD");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        var bob = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, cobrado, "BOB"), ctx));
        var usd = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, new BigDecimal("0.00"), "USD"), ctx));

        assertThat(bob.totalCobrado()).isEqualByComparingTo("18.00");
        assertThat(usd.moneda()).isEqualTo("USD");
        assertThat(usd.totalCobrado()).isEqualByComparingTo("0.00");
        assertThat(usd.ingresoNeto()).isEqualByComparingTo("0.00");
        assertThat(filasDe(periodo))
                .containsExactly("BOB cobrado=18.00 costo=0.00 neto=18.00", "USD cobrado=0.00 costo=0.00 neto=0.00");
    }

    @Test
    @DisplayName(
            "Dado un mes con dos monedas ya liquidado por moneda · Cuando se reintenta el cierre de cada moneda · Entonces se devuelve la misma liquidación de esa moneda, sin escribir otra fila ni otro evento")
    void reEjecucionPorMoneda() {
        String periodo = periodoDe(11);
        BigDecimal enBolivianos = cobrados(periodo, 1, "BOB");
        BigDecimal enDolares = cobrados(periodo, 1, "USD");
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        var bob1 = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enBolivianos, "BOB"), ctx));
        var usd1 = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enDolares, "USD"), ctx));

        var bob2 = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enBolivianos, "BOB"), ctx));
        var usd2 = transaccion.execute(
                t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, enDolares, "USD"), ctx));

        assertThat(bob2.yaExistia()).isTrue();
        assertThat(bob2.liquidacionId()).isEqualTo(bob1.liquidacionId());
        assertThat(bob2.moneda()).isEqualTo("BOB");
        assertThat(usd2.yaExistia()).isTrue();
        assertThat(usd2.liquidacionId()).isEqualTo(usd1.liquidacionId());
        assertThat(usd2.moneda()).isEqualTo("USD");
        assertThat(liquidacionesDe(periodo)).isEqualTo(2);
        assertThat(cerradasEn(periodo, "BOB")).isEqualTo(1);
        assertThat(cerradasEn(periodo, "USD")).isEqualTo(1);
    }
}
