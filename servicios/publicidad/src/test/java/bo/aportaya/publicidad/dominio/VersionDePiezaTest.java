package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-112 · la huella cambia con cualquier cosa que se vea de la pieza, y con nada mas. */
class VersionDePiezaTest {

    @Test
    @DisplayName("el mismo contenido da la misma huella; cambiar el titulo, el texto o el recurso, otra")
    void cambiaConElContenido() {
        String leida = VersionDePieza.de("Pan", "Fresco", "socios/a", "IMAGEN");

        assertThat(VersionDePieza.de("Pan", "Fresco", "socios/a", "IMAGEN"))
                .isEqualTo(leida)
                .matches("[0-9a-f]{64}");
        assertThat(Set.of(
                        leida,
                        VersionDePieza.de("Pan.", "Fresco", "socios/a", "IMAGEN"),
                        VersionDePieza.de("Pan", "Fresco ", "socios/a", "IMAGEN"),
                        VersionDePieza.de("Pan", "Fresco", "socios/b", "IMAGEN"),
                        VersionDePieza.de("Pan", "Fresco", "socios/a", "VIDEO")))
                .hasSize(5);
    }

    @Test
    @DisplayName(
            "limite: sin texto no es lo mismo que texto vacio, y pasar letras de un campo al otro cambia la huella")
    void limites() {
        assertThat(VersionDePieza.de("Pan", null, "u", "IMAGEN"))
                .isNotEqualTo(VersionDePieza.de("Pan", "", "u", "IMAGEN"));
        assertThat(VersionDePieza.de("Pan1", "a", "u", "IMAGEN"))
                .isNotEqualTo(VersionDePieza.de("Pan", "1a", "u", "IMAGEN"));
        assertThat(VersionDePieza.de("a1:b", "c", "u", "IMAGEN"))
                .isNotEqualTo(VersionDePieza.de("a", "b1:c", "u", "IMAGEN"));
    }
}
