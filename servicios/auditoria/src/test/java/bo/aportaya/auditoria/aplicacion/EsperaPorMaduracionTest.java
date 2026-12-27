package bo.aportaya.auditoria.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

/** C7: la retencion a 60 dias se calcula 61 dias despues del cierre y todavia tiene que entrar en la publicacion. */
class EsperaPorMaduracionTest {

    private static final OffsetDateTime DIA_66 = OffsetDateTime.parse("2026-12-06T12:00:00-04:00");

    @Test
    void elIndicadorQueMaduraTieneLaEsperaMasLarga() {
        assertThat(RegistroDeIndicadores.aTiempo("RETENCION_60D", "2026-09", DIA_66))
                .isTrue();
        assertThat(RegistroDeIndicadores.aTiempo("RETENCION_60D", "2026-09", DIA_66.plusDays(1)))
                .isFalse();
    }

    @Test
    void losDemasSiguenConLosSieteDias() {
        assertThat(RegistroDeIndicadores.aTiempo("OTRO", "2026-09", DIA_66)).isFalse();
        assertThat(RegistroDeIndicadores.aTiempo("OTRO", "2026-09", OffsetDateTime.parse("2026-10-07T12:00:00-04:00")))
                .isTrue();
    }
}
