package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El informe de docs/operacion, tal cual esta escrito. Datos sinteticos, en una transaccion que se deshace. */
class CU08PermisosIncompatiblesJuntosTest extends BaseDeGobiernoCU08 {

    private static final String CONSULTA = "docs/operacion/permisos-incompatibles-juntos.sql";

    private static String consulta() {
        Path carpeta = Path.of("").toAbsolutePath();
        while (!Files.exists(carpeta.resolve(CONSULTA))) {
            carpeta = carpeta.getParent();
        }
        try {
            return Files.readString(carpeta.resolve(CONSULTA)).strip().replaceAll(";$", "");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> paresDe(UUID usuario) {
        return semilla.fetch(consulta()).stream()
                .filter(f -> usuario.equals(f.get("usuario_id", UUID.class)))
                .map(f -> f.get("permiso_a", String.class) + " + " + f.get("permiso_b", String.class))
                .toList();
    }

    private static void dar(UUID usuario, UUID rol) {
        semilla.execute(
                """
                INSERT INTO identidad.asignacion_rol (id, usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
                VALUES (gen_random_uuid(), ?, ?, 'GLOBAL', ?, now())
                """,
                usuario,
                rol,
                operador());
    }

    /** El par se declara despues de asignar, como cuando se siembra uno nuevo: la base ya no revisa lo que estaba. */
    private static void declararIncompatibles(String uno, String otro) {
        semilla.execute(
                """
                INSERT INTO identidad.par_incompatible (id, permiso_a_id, permiso_b_id, motivo)
                SELECT gen_random_uuid(), least(a.id, b.id), greatest(a.id, b.id), 'par de prueba'
                  FROM identidad.permiso a, identidad.permiso b
                 WHERE a.codigo = ? AND b.codigo = ?
                """,
                uno,
                otro);
    }

    @Test
    @DisplayName(
            "Dada una persona que junta dos permisos incompatibles · Cuando se corre el informe · Entonces aparece con ese par y conserva sus asignaciones; con uno solo no aparece")
    void listaSinQuitar() {
        enTransaccionQueSeDeshace(() -> {
            UUID junta = operador();
            UUID sola = operador();
            UUID unoDeDos = rol("PRUEBA_JUNTOS_A");
            UUID otro = rol("PRUEBA_JUNTOS_B");
            dar(junta, unoDeDos);
            dar(junta, otro);
            dar(sola, unoDeDos);
            declararIncompatibles("PRUEBA_JUNTOS_A", "PRUEBA_JUNTOS_B");

            assertThat(paresDe(junta)).hasSize(1).allMatch(p -> p.contains("PRUEBA_JUNTOS_A"));
            assertThat(paresDe(sola)).isEmpty();
            assertThat(semilla.fetchOne(
                                    """
                                    SELECT count(*)::int FROM identidad.asignacion_rol
                                     WHERE usuario_id = ? AND revocada_en IS NULL""",
                                    junta)
                            .get(0, Integer.class))
                    .isEqualTo(2);
        });
    }
}
