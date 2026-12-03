package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ConsultarCuotasDelPeriodo;
import bo.aportaya.plataforma.datos.Datos;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-15 / R8-18 · el conteo de cuotas que pide la reconciliacion de {@code grupos}, contra PostgreSQL real con el rol de
 * produccion ({@code SET LOCAL ROLE svc_aportes}) y el contexto de una sesion de servicio; datos sinteticos.
 */
class CU21CuotasDelPeriodoConsultaTest extends BaseDeCalendario {

    private static final LocalDate LIMITE = LocalDate.of(2026, 8, 12);
    private static final LocalDate GRACIA = LocalDate.of(2026, 8, 15);

    private int generadasConRolReal(UUID periodoId) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return new ConsultarCuotasDelPeriodo(new Datos(dsl)).generadas(periodoId, contextoDe(UUID.randomUUID()));
        });
    }

    @Test
    @DisplayName(
            "Dado un período con tres obligaciones vigentes y otro sin ninguna · Cuando grupos pregunta cuántas cuotas tiene "
                    + "cada período · Entonces recibe tres y cero, sin datos de personas ni importes")
    void cuentaLasCuotasDeCadaPeriodo() {
        fixtura.feriado(LocalDate.of(2026, 8, 6), "Feriado sintetico de prueba");
        var conCuotas = fixtura.periodoAbierto(3, LIMITE, GRACIA);
        var sinCuotas = fixtura.periodoAbierto(2, LIMITE, GRACIA);
        afirma(conCuotas, LIMITE, GRACIA);
        generar(conCuotas.periodoId());

        assertThat(generadasConRolReal(conCuotas.periodoId())).isEqualTo(3);
        assertThat(generadasConRolReal(sinCuotas.periodoId())).isZero();
    }
}
