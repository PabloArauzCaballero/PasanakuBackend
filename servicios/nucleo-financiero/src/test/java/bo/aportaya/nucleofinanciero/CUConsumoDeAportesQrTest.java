package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes.Resultado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M3 · el cobro por QR entra por el banco recaudador y queda ASENTADO (antes: {@code CANAL_SIN_BILLETERA}, sin asiento).
 *
 * <p>Supuesto contable <b>a confirmar con Pablo y con el contador</b>: Debe la cuenta del plan de la custodia (billetera
 * puente) / Haber el saldo del grupo. El productor (aportes) es un doble de contrato: el evento lleva los campos exactos que
 * {@code CU21CobrarAporte} emite. Tres niveles: correcto, limite (duplicado, mismo pago con otro evento, reversa) e invalido
 * (importe cero, moneda sin plan, grupo sin billetera).
 */
class CUConsumoDeAportesQrTest extends BaseDeAportes {

    private static final String QR = "QR_INTEROPERABLE";

    private String codigoDeLaCustodia() {
        return (String) dsl.fetchOne(
                        """
                        SELECT c.codigo FROM nucleo_financiero.cuenta_billetera b
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = b.cuenta_contable_id WHERE b.id = ?
                        """,
                        puente)
                .get(0);
    }

    @Test
    @DisplayName(
            "correcto: un cobro por QR de Bs 500 deja DEBE custodia / HABER grupo, mueve la puente y el grupo, no toca la"
                    + " billetera del pagador y publica aporte_aplicado")
    void elCobroPorQrSeAsienta() {
        var a = aporte("1000.00");
        var e = cobrado(a, "500.00", "BOB", QR);
        BigDecimal custodiaAntes = saldoDelMayor(codigoDeLaCustodia());
        BigDecimal gruposAntes = saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB"));
        BigDecimal puenteAntes = saldoDelLibro(puente);

        var salida = procesar(e);

        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        // La billetera del pagador no se toca: el dinero no salio de ella.
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("1000.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
        assertThat(saldoDelLibro(puente).subtract(puenteAntes)).isEqualByComparingTo("-500.00");
        var partidas = dsl.fetch(
                """
                SELECT c.codigo, m.debe, m.haber FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE m.asiento_id = ? ORDER BY m.debe DESC
                """,
                salida.asientoId().orElseThrow());
        assertThat(partidas).hasSize(2);
        assertThat(partidas.get(0).get(0)).isEqualTo(codigoDeLaCustodia());
        assertThat((BigDecimal) partidas.get(0).get(1)).isEqualByComparingTo("500.00");
        assertThat(partidas.get(1).get(0)).isEqualTo(MAPEO.get("SALDO_GRUPOS.BOB"));
        assertThat((BigDecimal) partidas.get(1).get(2)).isEqualByComparingTo("500.00");
        // Cuadre desde el MAYOR: la custodia (deudora) sube 500 y el pasivo del grupo (acreedor) sube 500.
        assertThat(saldoDelMayor(codigoDeLaCustodia()).subtract(custodiaAntes)).isEqualByComparingTo("-500.00");
        assertThat(saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB")).subtract(gruposAntes))
                .isEqualByComparingTo("500.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
        var sumas = dsl.fetchOne(
                "SELECT SUM(debe), SUM(haber) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                salida.asientoId().orElseThrow());
        assertThat((BigDecimal) sumas.get(0)).isEqualByComparingTo((BigDecimal) sumas.get(1));
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.aporte_aplicado' AND agregado_id = ?
                        """,
                        a.obligacion()))
                .isEqualTo(1);
        System.out.println("ASIENTO | cobro QR pago=" + e.pagoId() + " | DEBE " + codigoDeLaCustodia()
                + " 500.00 | HABER " + MAPEO.get("SALDO_GRUPOS.BOB") + " 500.00 | suma debe = suma haber = "
                + sumas.get(0));
    }

    @Test
    @DisplayName("limite: el mismo evento dos veces y el mismo pago con otro id de evento mueven la plata UNA vez")
    void duplicadoDelCobroPorQr() {
        var a = aporte("0.00");
        var e = cobrado(a, "300.00", "BOB", QR);

        assertThat(procesar(e).resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(procesar(e).resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(procesar(reenviado(e)).resultado()).isEqualTo(Resultado.YA_APLICADO);

        assertThat(transacciones(a.obligacion())).isEqualTo(1);
        assertThat(asientosDeAportes(a.grupo())).isEqualTo(1);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("300.00");
        System.out.println("IDEMPOTENCIA | cobro QR pago=" + e.pagoId()
                + " | APLICADO, DUPLICADO, YA_APLICADO | transacciones=1 asientos=1");
    }

    @Test
    @DisplayName(
            "limite: el importe minimo (0.01) se asienta exacto y la reversa deja un CONTRA-ASIENTO, sin editar el original")
    void importeMinimoYReversa() {
        var a = aporte("0.00");
        var salida = procesar(cobrado(a, "0.01", "BOB", QR));
        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.01");

        BigDecimal custodiaConCobro = saldoDelMayor(codigoDeLaCustodia());
        BigDecimal gruposConCobro = saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB"));
        UUID autoriza = fixtura.usuario();
        var reverso = Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new EntradaReverso(
                        "rev-qr-" + UUID.randomUUID(),
                        salida.transaccionId().orElseThrow(),
                        "ANULACION",
                        "Reversa del cobro por QR acreditado por error documentado"),
                contextoDe(fixtura.usuario()),
                autoriza);
        assertThat(reverso.generaObligacionDeRestitucion()).isFalse();
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE asiento_reversa_id = ?",
                        salida.asientoId().orElseThrow()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                        salida.asientoId().orElseThrow()))
                .isEqualTo(2);
        assertThat(saldoDelMayor(codigoDeLaCustodia()).subtract(custodiaConCobro))
                .isEqualByComparingTo("0.01");
        assertThat(saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB")).subtract(gruposConCobro))
                .isEqualByComparingTo("-0.01");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        System.out.println("REVERSA | cobro QR | contra-asiento del asiento "
                + salida.asientoId().orElseThrow() + " | reverso del libro " + reverso.transaccionReversoId());
    }

    @Test
    @DisplayName("invalido: importe cero, moneda sin plan y grupo sin billetera no asientan nada")
    void rechazosDelCobroPorQr() {
        var a = aporte("0.00");

        var cero = cobrado(a, "0.00", "BOB", QR);
        assertThatThrownBy(() -> procesar(cero))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-07"));

        // Dolares: el plan MINIMO solo tiene cuentas en BOB; no se inventa una (AP-CU24-02).
        var usd = cobrado(a, "10.00", "USD", QR);
        billeteraDelGrupo(a.grupo(), "USD", false);
        assertThatThrownBy(() -> procesar(usd))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-02"));

        // Un grupo sin billetera en BOB: AP-CU12-02, sin marcar el evento (el reproceso lo aplica al abrirla).
        var sinGrupo = aporte("0.00");
        dslFixtura.execute("DELETE FROM nucleo_financiero.cuenta_billetera WHERE id = ?", sinGrupo.billeteraDelGrupo());
        var huerfano = cobrado(sinGrupo, "50.00", "BOB", QR);
        assertThatThrownBy(() -> procesar(huerfano))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU12-02"));

        assertThat(transacciones(a.obligacion())).isZero();
        assertThat(asientosDeAportes(a.grupo())).isZero();
        assertThat(marcas(cero.eventoId())).isZero();
        assertThat(marcas(usd.eventoId())).isZero();
        assertThat(marcas(huerfano.eventoId())).isZero();
        assertThat(asientosDeAportes(sinGrupo.grupo())).isZero();
    }
}
