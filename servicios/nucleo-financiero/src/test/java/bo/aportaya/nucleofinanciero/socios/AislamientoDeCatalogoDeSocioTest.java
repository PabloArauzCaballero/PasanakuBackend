package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Hallazgo H9 de la revision R0 de #636: la base del retiro del socio inserta los limites RETIRO/ESTANDAR del catalogo
 * y las pruebas de CU-11 asumen el catalogo vacio al empezar ({@code ex_limite_vigencia}): si las de L2 corren antes y
 * no limpian, CU-11 falla segun el orden de las clases (regla 80.3.5 y 80.3.7). Corre el ciclo de vida completo de
 * {@link BaseDeRetiroDeSocio} ({@code @BeforeEach} y todos sus {@code @AfterEach}) sobre una instancia propia y exige
 * que el catalogo quede como estaba.
 */
class AislamientoDeCatalogoDeSocioTest extends BaseDeSocios {

    /** Una prueba cualquiera de L2: solo importa su ciclo de vida. */
    static final class UnaPruebaDeRetiro extends BaseDeRetiroDeSocio {}

    int limitesDeRetiroEstandar() {
        return contar(
                """
                SELECT count(*) FROM catalogo.limite_operativo_billetera
                WHERE concepto = 'RETIRO' AND nivel_debida_diligencia = 'ESTANDAR'
                """);
    }

    @Test
    @DisplayName("aislamiento: tras una prueba del retiro del socio, el catalogo de limites queda como estaba")
    void catalogoComoEstaba() throws Exception {
        int antes = limitesDeRetiroEstandar();
        var prueba = new UnaPruebaDeRetiro();

        prueba.preparar();
        assertThat(limitesDeRetiroEstandar())
                .as("la base de L2 tiene sus limites mientras corre")
                .isGreaterThanOrEqualTo(3);
        for (Class<?> c = prueba.getClass(); c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.isAnnotationPresent(AfterEach.class)) {
                    m.setAccessible(true);
                    m.invoke(prueba);
                }
            }
        }

        assertThat(limitesDeRetiroEstandar())
                .as("limites que la prueba dejo en el catalogo")
                .isEqualTo(antes);
    }
}
