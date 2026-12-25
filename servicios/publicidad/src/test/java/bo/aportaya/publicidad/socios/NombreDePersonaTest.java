package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.dominio.NombreDePersona;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** R-PUB-35 · cuanto se parece un nombre a otro. Nombres SINTETICOS. */
class NombreDePersonaTest {

    @ParameterizedTest(name = "{0} {1} y {2}: {3}")
    @CsvSource({
        "María Elena, Quispe Rojas, QUISPE ROJAS MARIA ELENA, IGUAL",
        "Ana, Ñáñez, Ana Nanez Soto, IGUAL",
        "Ana María, de la Cruz, Cruz Ana Maria, IGUAL",
        "Brian, O'Higgins, Brian O’Higgins, IGUAL",
        "María, Quispe, Maria Quizpe Rojas, PARECIDO",
        "Fernanda, Choquehuanca, Fernada Choquehuenca, PARECIDO",
        "Laura, Pérez López, Laura Perez de Gutierrez, PARECIDO",
        "Laura, Mamani, Luara Mamani, PARECIDO",
        "María, Quispe, María Mamani, NADA",
        "Juana, Quispe, Pedro Quispe, NADA",
        "Eva, Paz, Ema Paz, NADA",
        "Ana, '', Ana Rojas, NADA",
        "Ana Rojas, '', Anna Rojas, NADA",
        "Carla Rojas, '', Karla Rojas, PARECIDO"
    })
    @DisplayName("igual sin tildes, orden ni partículas; parecido con un nombre y un apellido; un solo dato no alcanza")
    void compara(String nombres, String apellidos, String dueno, String esperado) {
        assertThat(NombreDePersona.comparar(nombres, apellidos, dueno)
                        .map(Enum::name)
                        .orElse("NADA"))
                .isEqualTo(esperado);
    }
}
