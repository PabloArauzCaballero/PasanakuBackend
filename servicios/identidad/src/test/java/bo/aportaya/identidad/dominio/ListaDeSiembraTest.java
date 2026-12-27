package bo.aportaya.identidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-197 · La lista de siembra. Correos con dominios reservados (RFC 2606). */
class ListaDeSiembraTest {

    private static final List<String> ROLES = List.of("SOPORTE", "SUPER_ADMIN", "TESORERIA");

    @Test
    @DisplayName("correcto: una casilla con * da un alias por rol y una linea propia gana sobre el alias")
    void comodin() {
        var lista = ListaDeSiembra.leer("*=Persona@example.com\n super_admin = jefa@example.org # la duena", ROLES);
        assertThat(lista)
                .containsEntry("SOPORTE", "persona+soporte@example.com")
                .containsEntry("SUPER_ADMIN", "jefa@example.org")
                .containsEntry("TESORERIA", "persona+tesoreria@example.com")
                .hasSize(3);
    }

    @Test
    @DisplayName("limite: el comodin siembra los 14 roles raiz; una especialidad solo entra con su propia linea")
    void comodinSoloRaiz() {
        var roles = new java.util.ArrayList<>(RolesParaPersonalInterno.RAIZ);
        roles.add("MODERADOR_DE_PRUEBA");
        assertThat(ListaDeSiembra.leer("*=a@example.com", roles))
                .hasSize(14)
                .doesNotContainKey("MODERADOR_DE_PRUEBA");
        assertThat(ListaDeSiembra.leer("*=a@example.com\nMODERADOR_DE_PRUEBA=b@example.com", roles))
                .hasSize(15);
    }

    @Test
    @DisplayName("limite: sin comodin solo van los roles nombrados; comas, lineas vacias y comentarios se admiten")
    void soloLosNombrados() {
        assertThat(ListaDeSiembra.leer("# lista\n\nSOPORTE=a@example.com,TESORERIA=b@example.com,", ROLES))
                .containsOnlyKeys("SOPORTE", "TESORERIA");
        assertThat(ListaDeSiembra.leer(" \n", ROLES)).isEmpty();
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
            assertThatThrownBy(() -> ListaDeSiembra.leer(mala, ROLES))
                    .as(mala)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("siembra")
                    .message()
                    .doesNotContainIgnoringCase("secreta");
        }
    }
}
