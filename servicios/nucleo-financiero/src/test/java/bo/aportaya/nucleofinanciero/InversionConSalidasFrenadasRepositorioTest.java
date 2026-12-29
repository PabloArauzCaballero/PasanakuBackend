package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.CU12AcreditarRescate.EntradaRescate;
import bo.aportaya.nucleofinanciero.aplicacion.CU13EjecutarConDestino.EntradaDebito;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 125 · una inversion con el importe ya apartado se completa aunque despues no se pueda sacar dinero, como una compra
 * confirmada: va a la custodia propia, no a un tercero, y el rescate vuelve a una billetera de la que tampoco sale. Una nueva, no.
 */
class InversionConSalidasFrenadasRepositorioTest extends BaseDeInversiones {

    @Test
    @DisplayName("la ya apartada se completa una vez, la nueva se rechaza, y lo rescatado entra")
    void yaApartada() {
        fixtura.limpiarBilleteras();
        sistemaFx.custodiaDeInversion("BOB");
        UUID persona = fixtura.usuario();
        UUID cuenta = fixtura.billetera(persona, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(cuenta, new BigDecimal("1000.00"));
        UUID orden = UUID.randomUUID();
        UUID retencion = retenerInversion(persona, cuenta, "300.00", orden);
        BaseDeSalidasFrenadas.aplicar(persona, false, OffsetDateTime.now().minusDays(1));

        var debito =
                new EntradaDebito("deb-" + orden, retencion, Dinero.de("300.00", Moneda.BOB), Optional.of(persona));
        var primera =
                transaccion.execute(t -> ejecucionCU.debitarInversion(debito, comoServicio("SERVICIO_INVERSIONES")));
        var segunda =
                transaccion.execute(t -> ejecucionCU.debitarInversion(debito, comoServicio("SERVICIO_INVERSIONES")));
        assertThat(segunda.transaccionId()).isEqualTo(primera.transaccionId());
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("700.00");

        ErrorDeNegocio nueva = catchThrowableOfType(
                ErrorDeNegocio.class, () -> retenerInversion(persona, cuenta, "10.00", UUID.randomUUID()));
        assertThat(nueva.codigo().valor()).isEqualTo("AP-CU13-20");

        transaccion.execute(t -> rescateCU.ejecutar(
                new EntradaRescate(
                        "res-" + orden, cuenta, Dinero.de("300.00", Moneda.BOB), UUID.randomUUID(), Optional.of(orden)),
                comoServicio("SERVICIO_INVERSIONES")));
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("1000.00");
        BigDecimal[] sumas = sistemaFx.sumas(primera.transaccionId());
        assertThat(sumas[0]).isEqualByComparingTo(sumas[1]).isEqualByComparingTo("300.00");
        sistemaFx.imprimir("inversion ya apartada, con las salidas frenadas", primera.transaccionId());
    }
}
