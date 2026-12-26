package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Moneda;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · quienes hay detras de los importes de garantia, y que pasa cuando se reversan. */
class CUReversosDeGarantiaTest extends BaseDeIndicadoresDeGarantia {

    @Test
    @DisplayName(
            "privacidad: cada cobertura suma la persona que incumplió, y los que comparan saldos quedan solo para el libro")
    void personas() {
        long antes = calcular(hoy().toString()).get(0).personas().total();

        cubrir("5000.00", true);
        cubrir("5000.00", true);
        cubrir("5000.00", false);

        var calculados = calcular(hoy().toString());
        assertThat(calculados.get(0).personas().total() - antes).isEqualTo(2);
        assertThat(calculados.get(1).personas()).isNotNull();
        assertThat(calculados).extracting(c -> c.soloLibro()).containsExactly(false, false, true, true);
    }

    @Test
    @DisplayName("compensa: con la cobertura reversada, el día queda sin datos y retira el importe que ya se publicó")
    void reversada() {
        LocalDate dia = LocalDate.of(2171, 3, 4);
        cubrirYRecuperarEn(Moneda.BOB, "500.00", "20.00", dia);
        assertThat(calcular(dia.toString()).get(0).indicador().valor()).isEqualByComparingTo("500.00");

        dslFixtura.execute(
                """
                UPDATE garantia.cobertura_incumplimiento SET estado = 'REVERSADA'
                 WHERE (aplicada_en AT TIME ZONE 'America/La_Paz')::date = ?
                """,
                dia);

        var despues = calcular(dia.toString());
        assertThat(despues.get(0).indicador().valor()).isNull();
        assertThat(despues.subList(0, 2))
                .allSatisfy(c -> assertThat(c.reconstruible()).isTrue());
    }

    @Test
    @DisplayName("reverso tardío: el abono queda en su mes, resta en el que se revirtió, y ahí la persona no cuenta")
    void abonoRevertidoDespues() {
        LocalDate dia = LocalDate.of(2172, 5, 6);
        cubrirYRecuperarEn(Moneda.BOB, "500.00", "120.00", dia, dia.plusMonths(2));

        var mayo = calcular("2172-05").get(1);
        assertThat(mayo.indicador().valor()).isEqualByComparingTo("120.00");
        assertThat(mayo.personas().total()).isEqualTo(1);
        var julio = calcular("2172-07").get(1);
        assertThat(julio.indicador().valor()).isEqualByComparingTo("-120.00");
        assertThat(julio.personas().total())
                .as("sumando los dos meses se cancela")
                .isZero();
        // Dentro del año se deshizo: el importe es cero y no hay nadie detras.
        assertThat(calcular("2172").get(1).personas().total()).isZero();
    }
}
