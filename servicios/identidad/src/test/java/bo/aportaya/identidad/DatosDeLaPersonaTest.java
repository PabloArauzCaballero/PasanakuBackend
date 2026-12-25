package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.DatosDeLaPersona;
import bo.aportaya.identidad.dominio.FechaDeNacimientoDelOperador;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-01 / R-SEG-31 · la unica regla de nombre, apellido y fecha de nacimiento, con sus bordes. */
class DatosDeLaPersonaTest {
    private static final LocalDate HOY = LocalDate.of(2026, 12, 25);

    @ParameterizedTest(name = "nacida el {0}, hoy {1}: {2}")
    @CsvSource({
        "2008-12-25, 2026-12-25, VALIDA", // cumple los 18 hoy
        "2008-12-26, 2026-12-25, MENOR", // le falta un dia
        "2004-02-29, 2022-02-28, MENOR", // bisiesto: en el ano comun los cumple el 1 de marzo
        "2004-02-29, 2022-03-01, VALIDA",
        "2010-02-28, 2028-02-29, VALIDA",
        "2026-12-25, 2026-12-25, MENOR", // nacio hoy
        "2026-12-26, 2026-12-25, FALTA_O_FUTURA",
        "1906-12-25, 2026-12-25, VALIDA", // 120 justos
        "1906-12-24, 2026-12-25, DEMASIADO_ANTIGUA",
        "0001-01-01, 2026-12-25, DEMASIADO_ANTIGUA"
    })
    @DisplayName("rechaza · los bordes de la fecha de nacimiento")
    void bordes(LocalDate fecha, LocalDate hoy, DatosDeLaPersona.Fecha esperada) {
        assertThat(DatosDeLaPersona.revisar(fecha, hoy, 18)).isEqualTo(esperada);
    }

    @Test
    @DisplayName("rechaza · con la edad minima en 21, quien tiene 20 no entra y el error dice cuantos hacen falta")
    void edadMinimaConfigurable() {
        assertThatThrownBy(() -> DatosDeLaPersona.exigir("Ana", "Quispe", LocalDate.of(2006, 1, 1), HOY, 21))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU01-16");
                    assertThat(e.detalle())
                            .containsEntry("campo", "fechaNacimiento")
                            .containsEntry("edadMinima", 21);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\u00a0\u00a0\u00a0", "\u200b\u200b", "--", "12", "\t\n", "A"})
    @DisplayName("rechaza · un nombre sin letras, invisible o de un solo caracter")
    void nombresVacios(String nombre) {
        assertThatThrownBy(() -> DatosDeLaPersona.exigir(nombre, "Quispe", LocalDate.of(1990, 1, 1), HOY, 18))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU01-17");
                    assertThat(e.detalle()).containsEntry("campo", "nombres");
                });
        assertThatThrownBy(() -> DatosDeLaPersona.exigir("Ana", nombre, LocalDate.of(1990, 1, 1), HOY, 18))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(e.detalle()).containsEntry("campo", "apellidos"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ñu", "María José", "O'Higgins", "Ana-Lía", "D. Ángel", "Þór", "李雷"})
    @DisplayName("rechaza · nada de esto: son nombres de verdad")
    void nombresDeVerdad(String nombre) {
        assertThatCode(() -> DatosDeLaPersona.exigir(nombre, nombre, LocalDate.of(1990, 1, 1), HOY, 18))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("rechaza · los espacios de mas y lo invisible no llegan a guardarse")
    void limpia() {
        assertThat(DatosDeLaPersona.limpiar("  Ana\u00a0 \u200bMaria\n")).isEqualTo("Ana Maria");
        assertThat(DatosDeLaPersona.limpiar(null)).isEmpty();
    }

    @Test
    @DisplayName("rechaza · la edad de una cuenta vieja mal cargada tambien se dice: menor o negativa")
    void edad() {
        assertThat(DatosDeLaPersona.edad(LocalDate.of(2008, 12, 26), HOY)).isEqualTo(17);
        assertThat(DatosDeLaPersona.edad(LocalDate.of(2008, 12, 25), HOY)).isEqualTo(18);
        assertThat(DatosDeLaPersona.edad(LocalDate.of(2027, 1, 1), HOY)).isNegative();
        assertThat(DatosDeLaPersona.edad(null, HOY)).isNull();
    }

    @Test
    @DisplayName("rechaza · el personal interno pasa por la misma regla, con sus codigos")
    void operador() {
        assertThatThrownBy(() -> FechaDeNacimientoDelOperador.exigirReal(LocalDate.of(1900, 1, 1), HOY))
                .hasMessageContaining("real");
        assertThatThrownBy(() -> FechaDeNacimientoDelOperador.exigirReal(LocalDate.of(2008, 12, 26), HOY))
                .hasMessageContaining("18");
        assertThatCode(() -> FechaDeNacimientoDelOperador.exigirReal(LocalDate.of(2008, 12, 25), HOY))
                .doesNotThrowAnyException();
    }
}
