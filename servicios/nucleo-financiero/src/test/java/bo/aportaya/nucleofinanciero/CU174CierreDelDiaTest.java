package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.CierreDiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condiciones 203 y 238 juntas · una recarga pagada un dia que ya se cerro cuenta el dia en que se registra. */
class CU174CierreDelDiaTest extends BaseDeRecargaSinAcreditar {

    @Test
    @DisplayName(
            "cuadre: la recarga pagada anteayer y acreditada hoy no cambia lo que sella el cierre de anteayer, y el final de cada dia es el inicial del siguiente")
    void pagadaUnDiaYaCerrado() {
        LocalDate hoy = Reloj.delSistema().hoy();
        LocalDate anteayer = hoy.minusDays(2);
        fixtura.abiertaDesde(cuenta, inicioDe(anteayer));
        fixtura.acreditar(cuenta, new BigDecimal("30.00"), inicioDe(anteayer).plusHours(12));
        assertThat(loQueSella(anteayer)).isEqualTo("30.00|1");

        UUID orden = vencida("50.00", Duration.ofDays(3));
        cobrada(orden, "50.00", inicioDe(anteayer).plusHours(15));
        flujo.confirmar(orden, sistema);
        assertThat(saldo()).isEqualTo(80);

        assertThat(loQueSella(anteayer)).isEqualTo("30.00|1");
        assertThat(loQueSella(hoy.minusDays(1))).isEqualTo("30.00|0");
        assertThat(loQueSella(hoy)).isEqualTo("80.00|1");
        assertThat(texto(
                        """
                        SELECT (t.ocurrida_en AT TIME ZONE 'America/La_Paz')::date
                          FROM nucleo_financiero.transaccion_billetera t
                          JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = t.id
                         WHERE m.cuenta_billetera_id = ? AND m.monto = 50""",
                        cuenta))
                .as("la fecha en que se pago no se pierde")
                .isEqualTo(anteayer.toString());
    }

    private static OffsetDateTime inicioDe(LocalDate dia) {
        return dia.atStartOfDay(Reloj.ZONA).toOffsetDateTime();
    }

    /** Lo que CU-51 guardaria de esta cuenta. No se cierra: una foto no se borra, y otras pruebas cierran estos mismos dias. */
    private String loQueSella(LocalDate dia) {
        return transaccion.execute(t -> new Datos(dsl).conContexto(sistema, x -> new CierreDiarioRepositorio()
                .saldosDelDia(x, inicioDe(dia), inicioDe(dia.plusDays(1))).stream()
                        .filter(s -> s.cuentaId().equals(cuenta))
                        .map(s -> s.disponible().monto() + "|" + s.movimientos())
                        .findFirst()
                        .orElseThrow()));
    }
}
