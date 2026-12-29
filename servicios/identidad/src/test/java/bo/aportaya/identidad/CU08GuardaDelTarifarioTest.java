package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** D-2 (decision del dueno): Finanzas propone el tarifario, Contabilidad lo publica y los demas dejan de hacerlo. */
class CU08GuardaDelTarifarioTest extends BaseDeGuardas {

    @Test
    @DisplayName(
            "Dado personas en Finanzas y Contabilidad · Cuando se aplica D-2 · Entonces el tarifario lo propone Finanzas, lo decide Contabilidad y el administrador y Comercial dejan de hacerlo")
    void elTarifarioPasaAFinanzasYContabilidad() {
        var pierden = new TreeSet<>(deLosAdministradores(Set.of(
                "TARIFARIO_PUBLICAR", "TARIFARIO_PROPONER", "TARIFARIO_ADMINISTRAR", "TARIFARIO_PARAMETRO_DECIDIR")));
        pierden.addAll(Set.of("COMERCIAL TARIFARIO_ADMINISTRAR", "COMERCIAL TARIFARIO_PARAMETRO_DECIDIR"));
        var suman = new TreeSet<String>();
        Set.of("TARIFARIO_PROPONER", "TARIFARIO_ADMINISTRAR", "TARIFARIO_CONSULTAR")
                .forEach(p -> suman.add("FINANCE_MANAGER " + p));
        Set.of("TARIFARIO_PUBLICAR", "TARIFARIO_PARAMETRO_DECIDIR", "TARIFARIO_CONSULTAR")
                .forEach(p -> suman.add("CONTABILIDAD " + p));

        probar("D-2", Map.of("FINANCE_MANAGER", 1, "CONTABILIDAD", 2), pierden, suman);
    }

    @Test
    @DisplayName("Dado D-2 aplicada · Cuando se concede a mano publicar al administrador · Entonces la base lo rechaza")
    void elTarifarioNoVuelve() {
        enTransaccionQueSeDeshace(() -> {
            comoHoy(Set.of("TARIFARIO_PUBLICAR"));
            persona("FINANCE_MANAGER");
            persona("CONTABILIDAD");
            persona("CONTABILIDAD");
            semilla.execute(bloque("D-2"));

            assertThatThrownBy(
                            () -> semilla.execute(
                                    """
                            INSERT INTO identidad.rol_permiso (rol_id, permiso_id)
                            SELECT r.id, p.id FROM identidad.rol r, identidad.permiso p
                             WHERE r.codigo = 'SUPER_ADMIN' AND p.codigo = 'TARIFARIO_PUBLICAR'
                            """))
                    .hasMessageContaining("R-SEG-32");
        });
    }
}
