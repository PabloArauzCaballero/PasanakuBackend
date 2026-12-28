package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-197 · La lista de siembra. Correos con dominios reservados (RFC 2606). */
class ListaDeSiembraTest {

    private static final List<String> ROLES = List.of("SOPORTE", "SUPER_ADMIN", "TESORERIA");
    private static final Set<String> RAICES = Set.copyOf(ROLES);

    @Test
    @DisplayName("correcto: una casilla con * da un alias por rol y una linea propia gana sobre el alias")
    void comodin() {
        var lista =
                ListaDeSiembra.leer("*=Persona@example.com\n super_admin = jefa@example.org # la duena", ROLES, RAICES);
        assertThat(lista)
                .containsEntry("SOPORTE", "persona+soporte@example.com")
                .containsEntry("SUPER_ADMIN", "jefa@example.org")
                .containsEntry("TESORERIA", "persona+tesoreria@example.com")
                .hasSize(3);
    }

    @Test
    @DisplayName("limite: el comodin siembra los roles raiz; una especialidad solo entra con su propia linea")
    void comodinSoloRaiz() {
        var roles = List.of("SOPORTE", "MODERADOR_DE_PRUEBA");
        var raices = Set.of("SOPORTE");
        assertThat(ListaDeSiembra.leer("*=a@example.com", roles, raices)).containsOnlyKeys("SOPORTE");
        assertThat(ListaDeSiembra.leer("*=a@example.com\nMODERADOR_DE_PRUEBA=b@example.com", roles, raices))
                .containsOnlyKeys("SOPORTE", "MODERADOR_DE_PRUEBA");
    }

    @Test
    @DisplayName("limite: sin comodin solo van los roles nombrados; comas, lineas vacias y comentarios se admiten")
    void soloLosNombrados() {
        assertThat(ListaDeSiembra.leer("# lista\n\nSOPORTE=a@example.com,TESORERIA=b@example.com,", ROLES, RAICES))
                .containsOnlyKeys("SOPORTE", "TESORERIA");
        assertThat(ListaDeSiembra.leer(" \n", ROLES, RAICES)).isEmpty();
    }

    @Test
    @DisplayName(
            "invalido: rol desconocido, repetido, correo mal escrito o compartido se rechazan sin mostrar el correo")
    void invalidos() {
        for (String mala : List.of(
                "SERVICIO_KYC=secreta@example.com",
                "SOPORTE=secreta",
                "secreta@example.com",
                "SOPORTE=secreta@example.com\nSOPORTE=otra.secreta@example.com",
                "SOPORTE=secreta@example.com\nTESORERIA=SECRETA@example.com",
                "SOPORTE=secreta'--@example.com",
                "SOPORTE=secreta" + "a".repeat(150) + "@example.com")) {
            assertThatThrownBy(() -> ListaDeSiembra.leer(mala, ROLES, RAICES))
                    .as(mala)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("siembra")
                    .message()
                    .doesNotContainIgnoringCase("secreta");
        }
    }
}
