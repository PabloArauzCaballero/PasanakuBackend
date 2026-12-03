package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.PeriodoAbierto;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo;
import bo.aportaya.plataforma.datos.Datos;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** P-16 · descubrimiento (H1.S1.M1): que hace HOY la apertura del periodo 2 con una cuota del 1 vencida e impaga. */
class CU21P16PeriodoConImpagasTest extends BaseDeCalendario {

    private static final LocalDate LIMITE_1 = LocalDate.of(2026, 6, 12);
    private static final LocalDate GRACIA_1 = LocalDate.of(2026, 6, 15);
    private static final LocalDate LIMITE_2 = LocalDate.of(2026, 7, 10);
    private static final LocalDate GRACIA_2 = LocalDate.of(2026, 7, 13);

    private CU21AbrirCuotaDelPeriodo.Salida procesar(PeriodoAbierto e) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return new CU21AbrirCuotaDelPeriodo(new Datos(dsl), consumidos, generador()).procesar(e);
        });
    }

    private static CalendarioDelPeriodo.Periodo periodo(
            FixturaDeAportes.PeriodoDePrueba p, UUID periodoId, int numero, LocalDate limite, LocalDate gracia) {
        var cupos = p.cupos().stream()
                .map(c -> new CalendarioDelPeriodo.Cupo(c.cupoId(), c.participanteId(), bob("500.00")))
                .toList();
        return new CalendarioDelPeriodo.Periodo(periodoId, p.grupoId(), numero, "ABIERTO", limite, gracia, cupos);
    }

    @Test
    @DisplayName("HOY: abrir el periodo 2 deja la cuota vencida e impaga del 1 en PENDIENTE (P-16 pide EN_MORA)")
    void impagaVencidaPasaAEnMora() {
        fixtura.feriado(LocalDate.of(2026, 6, 6), "Dia del Maestro - sintetico de prueba");
        var p = fixtura.periodoAbierto(1, LIMITE_1, GRACIA_1);
        procesar(new PeriodoAbierto(UUID.randomUUID(), UUID.randomUUID(), periodo(p, p.periodoId(), 1, LIMITE_1, GRACIA_1)));
        UUID periodo2 = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO grupos.periodo (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,"
                        + " fecha_entrega_prevista, estado, monto_objetivo, monto_recaudado, cupos_morosos)"
                        + " VALUES (?, ?, 2, ?, ?, ?, ?, 'ABIERTO', 500, 0, 0)",
                periodo2, p.grupoId(), LIMITE_2.minusDays(20), LIMITE_2, GRACIA_2, GRACIA_2.plusDays(2));

        procesar(new PeriodoAbierto(UUID.randomUUID(), UUID.randomUUID(), periodo(p, periodo2, 2, LIMITE_2, GRACIA_2)));

        String estado = dsl.fetchOne(
                        "SELECT estado FROM aportes.obligacion_aporte WHERE periodo_id = ?", p.periodoId())
                .get(0, String.class);
        assertThat(estado).isEqualTo("EN_MORA");
    }
}
