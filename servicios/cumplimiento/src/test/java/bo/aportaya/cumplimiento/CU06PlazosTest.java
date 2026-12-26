package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Situacion;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-06 y R-UIF-24 · los seis plazos, antes y despues de vencer. */
class CU06PlazosTest extends EscenarioDePlazos {

    @Test
    @DisplayName(
            "Dado un plazo de Cumplimiento sin atender · Cuando se acerca su fecha y cuando la pasa · Entonces aparece por vencer y después vencido, y atenderlo lo saca")
    void losSeis() {
        casos.unoDeCada("2030-06-17");
        assertThat(pagina(Instant.parse("2030-06-10T16:00:00Z"), Optional.empty(), 100)
                        .items())
                .as("siete dias antes todavia no")
                .isEmpty();

        var antes = pagina(HOY, Optional.empty(), 100);
        assertThat(antes.items()).extracting(PlazoDeCumplimiento::tipo).containsExactlyInAnyOrder(Tipo.values());
        assertThat(antes.items()).allSatisfy(p -> {
            assertThat(p.situacion()).isEqualTo(Situacion.POR_VENCER);
            assertThat(p.venceEl()).contains(LocalDate.of(2030, 6, 17));
        });

        var despues = pagina(Instant.parse("2030-06-18T16:00:00Z"), Optional.empty(), 100);
        assertThat(despues.totales()).containsEntry(Situacion.VENCIDO, 6).containsEntry(Situacion.POR_VENCER, 0);

        casos.atenderTodo();
        assertThat(pagina(Instant.parse("2030-06-18T16:00:00Z"), Optional.empty(), 100)
                        .items())
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza por R-UIF-24 horas para tomarla en otro tipo, en cero, o un aviso negativo")
    void numerosImposibles() {
        for (String cambio : List.of(
                "horas_para_tomarla = 5 WHERE tipo = 'RECLAMO'",
                "horas_para_tomarla = 0 WHERE tipo = 'ALERTA_SIN_ANALISTA'",
                "dias_de_aviso = -1 WHERE tipo = 'OFICIO'")) {
            assertThat(rechazaLaBase("UPDATE cumplimiento.plazo_de_cumplimiento SET %s".formatted(cambio)))
                    .contains("ck_plazocump_numeros");
        }
    }
}
