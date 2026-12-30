package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-TAR-28 · un dia mas viejo que la vigencia se carga solo si tiene operaciones esperando, con las mismas dos personas. */
class CotizacionDeDiaViejoRepositorioTest extends BaseDeCotizacionManual {

    @Test
    @DisplayName("con operaciones esperando se pide y la autoriza otra persona")
    void conPendientes() {
        LocalDate viejo = hoy.minusDays(40);
        esperando = Optional.of(Set.of(viejo));
        var pedida = pedir(viejo, "7.00", UUID.randomUUID(), una);
        assertThat(codigoDe(() -> autorizar(pedida.id(), una))).isEqualTo("AP-CU30-10");
        assertThat(autorizar(pedida.id(), otra).estado()).isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName("sin operaciones ese dia, o sin poder saberlo, se rechaza")
    void sinPendientes() {
        LocalDate viejo = hoy.minusDays(6);
        esperando = Optional.of(Set.of(hoy.minusDays(7)));
        assertThat(codigoDe(() -> pedir(viejo, "7.00", UUID.randomUUID(), una))).isEqualTo("AP-CU30-09");
        esperando = Optional.empty();
        assertThat(codigoDe(() -> pedir(viejo, "7.00", UUID.randomUUID(), una))).isEqualTo("AP-CU30-09");
        // El ultimo dia dentro de la vigencia no pregunta.
        assertThat(pedir(hoy.minusDays(5), "7.00", UUID.randomUUID(), una).estado())
                .isEqualTo("PEDIDA");
    }

    @Test
    @DisplayName("con solo el fin de semana pendiente se carga el viernes, y ningun dia anterior")
    void elViernesDeUnFinDeSemanaPendiente() {
        LocalDate sabado = hoy.minusDays(14).with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY));
        LocalDate viernes = sabado.minusDays(1);
        esperando = Optional.of(Set.of(sabado, sabado.plusDays(1)));
        assertThat(codigoDe(() -> pedir(viernes.minusDays(1), "7.00", UUID.randomUUID(), una)))
                .isEqualTo("AP-CU30-09");
        assertThat(pedir(viernes, "7.00", UUID.randomUUID(), una).estado()).isEqualTo("PEDIDA");
    }
}
