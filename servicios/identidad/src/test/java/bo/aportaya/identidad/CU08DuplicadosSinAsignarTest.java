package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.RolesParaPersonalInterno;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;

/** E13 H1.S1.M3 · un rol duplicado no se vuelve a dar, y a quien ya lo tiene no se le quita nada. */
class CU08DuplicadosSinAsignarTest extends BaseDeGobiernoCU08 {

    /** La base de prueba no trae las semillas: se marca el rol como lo marca el catalogo. */
    private static UUID rolDuplicado(String codigo) {
        UUID rol = rolLlamado(codigo);
        semilla.execute("UPDATE identidad.rol SET clase_catalogo = 'DUPLICADO' WHERE id = ?", rol);
        return rol;
    }

    private static List<String> enElCatalogo(String clase) throws IOException {
        String semillaDeRoles = Files.readString(Path.of("../../infra/seeders/minimos/10-roles-y-permisos.json"));
        return semilla.fetch(
                        """
                        SELECT f ->> 'codigo' FROM jsonb_array_elements(?::jsonb -> 'bloques') b
                        CROSS JOIN LATERAL jsonb_array_elements(b -> 'filas') f
                        WHERE b ->> 'tabla' = 'rol' AND f ->> 'clase_catalogo' = ?
                        """,
                        semillaDeRoles,
                        clase)
                .getValues(0, String.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"RISK_MANAGER", "COMPLIANCE_MANAGER", "COMPLIANCE_ANALYST", "AUDITOR_READONLY", "SUPPORT_AGENT"})
    @DisplayName("Dado un rol duplicado · Cuando alguien lo asigna · Entonces 403 y no se escribe nada")
    void unDuplicadoNoSeAsigna(String codigo) {
        enTransaccionQueSeDeshace(() -> {
            UUID destinatario = operador();
            UUID rol = rolDuplicado(codigo);

            assertThatThrownBy(() -> asignar(operador(), destinatario, rol)).isInstanceOf(AccessDeniedException.class);
            assertThat(columna("SELECT count(*) FROM identidad.asignacion_rol WHERE usuario_id = ?", destinatario))
                    .isEqualTo(0L);
            assertThat(columna("SELECT count(*) FROM identidad.solicitud_cambio_rol WHERE rol_id = ?", rol))
                    .isEqualTo(0L);
        });
    }

    @Test
    @DisplayName("Dado quien ya tiene un duplicado · Cuando se pide de nuevo · Entonces sigue valiendo, sin error")
    void laAsignacionVigenteSigueValiendo() {
        enTransaccionQueSeDeshace(() -> {
            UUID destinatario = operador();
            UUID rol = rolDuplicado("SUPPORT_AGENT");
            semilla.execute(
                    """
                    INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
                    VALUES (?, ?, 'GLOBAL', ?, now())
                    """,
                    destinatario,
                    rol,
                    operador());

            var repetida = asignar(operador(), destinatario, rol);

            assertThat(repetida.yaExistia()).isTrue();
            assertThat(columna(
                            "SELECT count(*) FROM identidad.asignacion_rol WHERE usuario_id = ? AND revocada_en IS NULL",
                            destinatario))
                    .isEqualTo(1L);
        });
    }

    @Test
    @DisplayName(
            "Dado el catálogo de roles · Cuando se listan los que se pueden dar · Entonces los originales y la jefatura financiera se ofrecen y los duplicados no")
    void queSeOfrece() throws IOException {
        var duplicados = enElCatalogo("DUPLICADO");

        assertThat(duplicados)
                .containsExactlyInAnyOrder(
                        "RISK_MANAGER",
                        "COMPLIANCE_MANAGER",
                        "COMPLIANCE_ANALYST",
                        "AUDITOR_READONLY",
                        "SUPPORT_AGENT");
        assertThat(enElCatalogo("RAIZ"))
                .hasSize(14)
                .contains("SOPORTE", "OFICIAL_CUMPLIMIENTO", "SUPER_ADMIN")
                .doesNotContain("FINANCE_MANAGER");
        assertThat(RolesParaPersonalInterno.admiteAsignacionNueva("FINANCE_MANAGER", "GLOBAL", null))
                .isTrue();
        assertThat(RolesParaPersonalInterno.admiteAsignacionNueva("SUPPORT_AGENT", "GLOBAL", "DUPLICADO"))
                .isFalse();
        // El que ya lo tiene sigue siendo personal: no pierde los codigos de respaldo ni nada de lo suyo.
        assertThat(RolesParaPersonalInterno.admite("SUPPORT_AGENT", "GLOBAL")).isTrue();
    }
}
