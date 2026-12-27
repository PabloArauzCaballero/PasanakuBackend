package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU12AcreditarRescate.EntradaRescate;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-094 · como esta hoy la semilla: la custodia de inversion todavia no declara su cuenta del plan. Datos sinteticos. */
class CU12RescateSinCuentaTest extends BaseDeInversiones {

    @Test
    @DisplayName(
            "rechaza: sin cuenta del plan para la custodia de inversion no se invierte (AP-CU24-02); el rescate se paga y el control lo informa sin asiento")
    void sinCuentaDelPlan() {
        UUID custodia = sistemaFx.custodiaDeInversion("BOB");
        UUID quien = fixtura.usuario();
        UUID cuenta = fixtura.billetera(quien, "ESTANDAR", new BigDecimal("500.00"));
        UUID orden = invertir(quien, cuenta, "500.00");
        var servicio = comoServicio("SERVICIO_INVERSIONES");
        UUID plan = dslFixtura
                .fetchOne("SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", custodia)
                .get(0, UUID.class);
        UUID dueno = fixtura.usuario();
        UUID suya = fixtura.billetera(dueno, "ESTANDAR", new BigDecimal("1000.00"));
        UUID retencion = retenerInversion(dueno, suya, "400.00", UUID.randomUUID());
        // Asi esta en la semilla: la cuenta la tiene que definir Contabilidad.
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = NULL WHERE id = ?", custodia);
        try {
            assertThatThrownBy(() -> transaccion.execute(t -> ejecucionCU.debitarInversion(
                            new bo.aportaya.nucleofinanciero.aplicacion.CU13EjecutarConDestino.EntradaDebito(
                                    "sin-plan",
                                    retencion,
                                    Dinero.de("400.00", Moneda.BOB),
                                    java.util.Optional.of(dueno)),
                            servicio)))
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU24-02"));
            var rescatado = transaccion.execute(t -> rescateCU.ejecutar(
                    new EntradaRescate(
                            "sin-plan",
                            cuenta,
                            Dinero.de("300.00", Moneda.BOB),
                            UUID.randomUUID(),
                            java.util.Optional.of(orden)),
                    servicio));
            Asentado.exigirQueFalte(dslFixtura, rescatado.transaccionId(), SituacionContable.SIN_REGLA_CONTABLE);
        } finally {
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?",
                    plan,
                    custodia);
        }
        // Los 400 siguen apartados: ni salieron ni se perdieron.
        assertThat(sistemaFx.saldoDelLibro(suya)).isEqualByComparingTo("600.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.retencion_saldo WHERE id = ? AND estado = 'VIGENTE'",
                        retencion))
                .isEqualTo(1);
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("300.00");
    }
}
