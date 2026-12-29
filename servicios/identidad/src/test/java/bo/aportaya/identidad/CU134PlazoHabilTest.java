package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-134: los plazos que quedan guardados en la base respetan los cinco dias habiles, se corra el dia que se corra. */
class CU134PlazoHabilTest extends EscenarioDeCU134 {

    private static long diasDeSemana(OffsetDateTime desde, OffsetDateTime hasta) {
        var primero = desde.atZoneSameInstant(Reloj.ZONA).toLocalDate().plusDays(1);
        var ultimo = hasta.atZoneSameInstant(Reloj.ZONA).toLocalDate();
        return primero.datesUntil(ultimo.plusDays(1))
                .filter(d -> d.getDayOfWeek().getValue() < 6)
                .count();
    }

    private static void entero(OffsetDateTime desde, OffsetDateTime limite) {
        ZonedDateTime local = limite.atZoneSameInstant(Reloj.ZONA);
        assertThat(diasDeSemana(desde, limite)).isGreaterThanOrEqualTo(5);
        assertThat(local.getDayOfWeek().getValue()).isLessThan(6);
        assertThat(local.toLocalTime()).isEqualTo(LocalTime.of(23, 59, 59));
    }

    @Test
    @DisplayName("rechaza contar sabados y domingos en el descargo y en la apelacion")
    void cincoDiasEnteros() {
        UUID analista = persona();
        UUID id = expedienteDecidido(analista, persona(), persona());
        var fila = siembra.fetchSingle(
                """
                SELECT notificada_en, fecha_limite_descargo, decidida_en, fecha_limite_apelacion
                  FROM identidad.expediente_medida_cuenta WHERE id = ?
                """,
                id);
        entero(fila.get(0, OffsetDateTime.class), fila.get(1, OffsetDateTime.class));
        entero(fila.get(2, OffsetDateTime.class), fila.get(3, OffsetDateTime.class));
    }
}
