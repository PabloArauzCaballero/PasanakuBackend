package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GRP-24 · al arrancar, el tope que fijo el grupo viaja en {@code grupo_iniciado} y ya no cambia. */
class CU69TopeDelRecargoAlIniciarTest extends BaseDeInicio {

    private UUID conTope(String tope) {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        fijar(grupo, tope);
        return grupo;
    }

    private void fijar(UUID grupo, String tope) {
        dslFixtura.execute(
                "UPDATE grupos.grupo SET tope_recargo_mora = ? WHERE id = ?",
                tope == null ? null : new BigDecimal(tope),
                grupo);
    }

    private Object topeDelEvento(UUID grupo) {
        return dslFixtura.fetchValue(
                "SELECT payload ->> 'topeRecargoMora' FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = 'grupos.grupo_iniciado'",
                grupo);
    }

    private String ultimoReglamento(UUID grupo) {
        return (String) dslFixtura.fetchValue(
                "SELECT contenido FROM grupos.reglamento_grupo WHERE grupo_id = ? ORDER BY version DESC LIMIT 1",
                grupo);
    }

    @Test
    @DisplayName(
            "cuadre: el tope viaja como cadena de dos decimales y sigue en la version del reglamento que publica el inicio")
    void viaja() {
        UUID grupo = conTope("35.5");

        iniciar(grupo, UUID.randomUUID(), organizador);

        assertThat(topeDelEvento(grupo)).isEqualTo("35.50");
        assertThat(ultimoReglamento(grupo)).contains("como maximo BOB 35.50 por cuota");
    }

    @Test
    @DisplayName("cuadre: sin tope propio el evento no lo trae y el reglamento no lo nombra")
    void sinTope() {
        UUID grupo = conTope(null);

        iniciar(grupo, UUID.randomUUID(), organizador);

        assertThat(topeDelEvento(grupo)).isNull();
        assertThat(ultimoReglamento(grupo)).doesNotContain("Recargo por mora");
    }

    @Test
    @DisplayName("rechaza: antes de arrancar el tope se puede cambiar; con el grupo en marcha, no")
    void enMarchaNoCambia() {
        UUID grupo = conTope("35.50");
        fijar(grupo, "20.00");
        iniciar(grupo, UUID.randomUUID(), organizador);

        assertThatThrownBy(() -> fijar(grupo, "90.00")).hasMessageContaining("R-GRP-24");
        assertThatThrownBy(() -> fijar(grupo, null)).hasMessageContaining("R-GRP-24");
        assertThat(topeDelEvento(grupo)).isEqualTo("20.00");
    }
}
