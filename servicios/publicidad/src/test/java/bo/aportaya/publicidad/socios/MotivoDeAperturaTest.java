package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.MotivoDeApertura;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-143 · sin un motivo escrito no hay con que pedir la apertura, asi que tampoco rastro sin motivo. */
class MotivoDeAperturaTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {
                "",
                "          ",
                ".         .",
                "..........",
                "\u00a0\u00a0\u00a0\u00a0\u00a0\u00a0\u00a0\u00a0\u00a0\u00a0",
                "\u200b\u200b\u200b\u200b\u200b\u200b\u200b\u200b\u200b\u200b",
                "\u115f\u115f\u115f\u115f\u115f\u115f\u115f\u115f\u115f\u115f",
                "\u1160\u1160\u1160\u1160\u1160\u1160\u1160\u1160\u1160\u1160",
                "\u3164\u3164\u3164\u3164\u3164\u3164\u3164\u3164\u3164\u3164",
                "\uffa0\uffa0\uffa0\uffa0\uffa0\uffa0\uffa0\uffa0\uffa0\uffa0",
                "   nueve123  ",
                "a b c d e f g h i"
            })
    @DisplayName("rechaza con 400 lo vacio, los espacios de cualquier tipo, los signos sueltos y menos de 10 letras")
    void sinTexto(String motivo) {
        assertThatThrownBy(() -> new MotivoDeApertura(motivo)).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
            assertThat(e.estado()).isEqualTo(400);
            assertThat(e.detalle()).containsEntry("campo", "motivo");
        });
    }

    @Test
    @DisplayName("limite: 10 letras y 200 caracteres entran, 201 no; los espacios de los bordes no cuentan")
    void limites() {
        assertThat(new MotivoDeApertura("  abcdefghij  ").texto()).isEqualTo("abcdefghij");
        assertThat(new MotivoDeApertura(" " + "a".repeat(200) + " ").texto()).hasSize(200);
        assertThatThrownBy(() -> new MotivoDeApertura("a".repeat(201))).isInstanceOf(ErrorDeSocio.class);
    }
}
