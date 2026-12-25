package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU51EjecutarCierreDiario;
import bo.aportaya.nucleofinanciero.aplicacion.CU51EjecutarCierreDiario.EntradaCierre;
import bo.aportaya.nucleofinanciero.infraestructura.CierreDiarioRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ConciliacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condiciones 203 y 238 juntas · una recarga pagada un dia que ya se cerro cuenta el dia en que se registra. */
class CU174CierreDelDiaTest extends BaseDeRecargaSinAcreditar {

    @BeforeEach
    @AfterEach
    void sinCierres() {
        dslFixtura.execute("DELETE FROM nucleo_financiero.cierre_diario");
    }

    @Test
    @DisplayName(
            "cuadre: la recarga pagada anteayer y acreditada hoy no cambia el dia cerrado, y el final de cada dia es el inicial del siguiente")
    void pagadaUnDiaYaCerrado() {
        LocalDate hoy = Reloj.delSistema().hoy();
        LocalDate anteayer = hoy.minusDays(2);
        fixtura.abiertaDesde(cuenta, anteayer.atStartOfDay(Reloj.ZONA).toOffsetDateTime());
        fixtura.acreditar(cuenta, new BigDecimal("30.00"), alMediodia(anteayer));
        cerrar(anteayer);

        UUID orden = vencida("50.00", Duration.ofDays(3));
        cobrada(orden, "50.00", alMediodia(anteayer).plusHours(3));
        flujo.confirmar(orden, sistema);
        assertThat(saldo()).isEqualTo(80);
        cerrar(anteayer);
        cerrar(hoy.minusDays(1));
        cerrar(hoy);

        assertThat(sellado(anteayer)).isEqualTo("30.00|1");
        assertThat(sellado(hoy.minusDays(1))).isEqualTo("30.00|0");
        assertThat(sellado(hoy)).isEqualTo("80.00|1");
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

    private static java.time.OffsetDateTime alMediodia(LocalDate dia) {
        return dia.atTime(12, 0).atZone(Reloj.ZONA).toOffsetDateTime();
    }

    private void cerrar(LocalDate dia) {
        var cierre = new CU51EjecutarCierreDiario(
                new Datos(dsl),
                new CierreDiarioRepositorio(),
                new ConciliacionRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        var contabilidad = ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        transaccion.execute(t -> cierre.ejecutar(
                new EntradaCierre(dia, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, Optional.empty(), 0, 0, true),
                contabilidad));
    }

    private String sellado(LocalDate dia) {
        return texto(
                """
                SELECT saldo_disponible || '|' || cantidad_movimientos FROM nucleo_financiero.saldo_diario_billetera
                 WHERE cuenta_billetera_id = ? AND fecha = ?""",
                cuenta,
                dia);
    }
}
