package bo.aportaya.auditoria.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.dominio.Tablero.Armado;
import bo.aportaya.auditoria.dominio.Tablero.Tarjeta;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El nombre de la copia de un tablero (CU-240). */
class TableroTest {

    private static String copiaDe(String nombre) {
        return new Armado(nombre, "MES", List.of(new Tarjeta("SALDO_CARGADO", "LINEA")))
                .copia(Set.of("SALDO_CARGADO"))
                .nombre();
    }

    @Test
    @DisplayName("correcto: antepone «Copia de»; límite: el nombre que justo entra no se corta")
    void entra() {
        assertThat(copiaDe("Caja")).isEqualTo("Copia de Caja");
        assertThat(copiaDe("a".repeat(51))).isEqualTo("Copia de " + "a".repeat(51));
        assertThat(copiaDe("a".repeat(52))).isEqualTo("Copia de " + "a".repeat(51));
    }

    @Test
    @DisplayName("límite: un emoji justo en el corte queda afuera entero, nunca partido")
    void emoji() {
        assertThat(copiaDe("a".repeat(50) + "📊📊")).isEqualTo("Copia de " + "a".repeat(50));
        assertThat(copiaDe("a".repeat(49) + "📊📊")).isEqualTo("Copia de " + "a".repeat(49) + "📊");
    }
}
