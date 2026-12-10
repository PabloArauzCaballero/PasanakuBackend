package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes.Resultado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M3 · el cobro por QR deja su asiento en el mayor. Contrapartida declarada (decision recomendada, a confirmar con
 * Pablo y el contador): DEBE la cuenta del plan de la billetera puente de custodia / HABER {@code SALDO_GRUPOS}. En el
 * libro: debito al puente, credito a la billetera del grupo. Base real.
 */
class CUConsumoDeAportesPorQrTest extends BaseDeAportes {

    @Test
    @DisplayName(
            "correcto · aporte QR de Bs 500: asiento DEBE custodia / HABER grupos por 500, el grupo sube 500, el puente"
                    + " baja 500 y la billetera del participante no se toca")
    void elQrQuedaAsentado() {
        var a = aporte("1000.00");
        var puenteAntes = saldoDelLibro(puente);
        var e = cobrado(a, "500.00", "BOB", "QR_INTEROPERABLE");

        var salida = procesar(e);

        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
        assertThat(saldoDelLibro(puente).subtract(puenteAntes)).isEqualByComparingTo("-500.00");
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("1000.00");
        var partidas = dsl.fetch(
                """
                SELECT c.codigo, m.debe, m.haber FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE m.asiento_id = ? ORDER BY m.debe DESC
                """,
                salida.asientoId().orElseThrow());
        assertThat(partidas).hasSize(2);
        assertThat(partidas.get(0).get(0)).isEqualTo(FixturaDeEspejo.actual().codigoCustodia());
        assertThat((BigDecimal) partidas.get(0).get(1)).isEqualByComparingTo("500.00");
        assertThat(partidas.get(1).get(0)).isEqualTo(MAPEO.get("SALDO_GRUPOS.BOB"));
        assertThat((BigDecimal) partidas.get(1).get(2)).isEqualByComparingTo("500.00");
        System.out.println("ASIENTO | aporte QR pago=" + e.pagoId() + " | DEBE custodia 500.00 | HABER "
                + MAPEO.get("SALDO_GRUPOS.BOB") + " 500.00 | suma debe = suma haber");
    }

    @Test
    @DisplayName(
            "limite · el mismo evento dos veces y el mismo pago con otro evento no duplican; un centavo se asienta")
    void idempotenteYCentavo() {
        var a = aporte("0.00");
        var e = cobrado(a, "0.01", "BOB", "QR_INTEROPERABLE");

        assertThat(procesar(e).resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(procesar(e).resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(procesar(reenviado(e)).resultado()).isEqualTo(Resultado.YA_APLICADO);

        assertThat(transacciones(a.obligacion())).isEqualTo(1);
        assertThat(asientosDeAportes(a.grupo())).isEqualTo(1);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.01");
    }

    @Test
    @DisplayName("invalido · importe cero (AP-CU24-07) y moneda sin cuenta del plan (AP-CU24-02) no escriben nada")
    void rechazos() {
        var a = aporte("100.00");
        var cero = cobrado(a, "0.00", "BOB", "QR_INTEROPERABLE");
        assertThatThrownBy(() -> procesar(cero))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-07"));

        var enDolares = cobrado(a, "10.00", "USD", "QR_INTEROPERABLE");
        assertThatThrownBy(() -> procesar(enDolares))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(x -> assertThat(codigo(x)).isIn("AP-CU24-02", "AP-CU12-02"));

        assertThat(transacciones(a.obligacion())).isZero();
        assertThat(asientosDeAportes(a.grupo())).isZero();
    }
}
