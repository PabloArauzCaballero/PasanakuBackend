package bo.aportaya.auditoria.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DescartesRecientesTest {

    private static final Instant T0 = Instant.parse("2026-12-25T10:00:30Z");

    @Test
    @DisplayName("cuenta la ultima hora: lo de hace 59 minutos entra, lo de hace 60 no, y un dia despues queda en cero")
    void ventana() {
        var d = new DescartesRecientes();
        d.anotar(T0);
        d.anotar(T0.plusSeconds(60));
        assertThat(d.total(T0.plusSeconds(59 * 60))).isEqualTo(2);
        assertThat(d.total(T0.plusSeconds(60 * 60))).isEqualTo(1);
        assertThat(d.total(T0.plusSeconds(24 * 3600))).isZero();
        d.anotar(T0.plusSeconds(24 * 3600));
        assertThat(d.total(T0.plusSeconds(24 * 3600))).isEqualTo(1);
    }
}
