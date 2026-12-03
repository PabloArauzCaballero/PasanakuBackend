package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.EntradaLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion.SalidaLiquidacion;
import bo.aportaya.tarifas.aplicacion.MonedaQueNoCoincide;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-35 · la moneda del cierre mensual en sus bordes y sus invalidos (EJEC-7b, B-10, regla 91.1.2), contra la base
 * real: moneda fuera del catalogo, costo sin moneda, mes vacio, saldo en otra moneda, reintento y fila vieja sin
 * moneda. El camino principal (una moneda, dos monedas por separado) esta en {@link CU35MonedaTest}.
 *
 * <p>Periodos propios ({@code 2200-nn}): los devengos son append-only y no se limpian entre pruebas.
 */
class CU35MonedaBordesTest extends BaseDeCU35Moneda {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"XYZ", "bob", "BO", "EUR"})
    @DisplayName(
            "Dado un mes con devengos en BOB · Cuando se pide el cierre con una moneda que no es ISO-4217 del catálogo · Entonces se rechaza la moneda y no se escribe nada")
    void monedaQueNoEsDelCatalogo(String moneda) {
        String periodo = periodoDe(12 + List.of("XYZ", "bob", "BO", "EUR").indexOf(moneda));
        BigDecimal cobrado = cobrados(periodo, 1, "BOB");
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(
                        t -> liquidacionCU.cerrar(new EntradaLiquidacion(periodo, 0, 0, cobrado, moneda), ctx)))
                .isInstanceOfSatisfying(
                        MonedaQueNoCoincide.class, e -> assertThat(e.campo()).isEqualTo("moneda"));

        assertThat(liquidacionesDe(periodo)).isZero();
        assertThat(eventosDelPeriodo(periodo)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un costo de proveedor sin moneda · Cuando se intenta guardar · Entonces la base lo rechaza y no entra a ninguna liquidación")
    void costoSinMoneda() {
        String periodo = periodoDe(20);
        assertThatThrownBy(() -> costoDeProveedor(periodo, "0.40", null)).hasMessageContaining("moneda");
        assertThat(contar("SELECT count(*)::int FROM tarifas.costo_proveedor_operacion WHERE periodo = ?", periodo))
                .isZero();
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
