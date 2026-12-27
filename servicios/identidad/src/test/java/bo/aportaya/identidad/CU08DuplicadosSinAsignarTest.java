package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.RolesParaPersonalInterno;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;

/** E13 H1.S1.M3 · un rol duplicado no se vuelve a dar, y a quien ya lo tiene no se le quita nada. */
class CU08DuplicadosSinAsignarTest extends BaseDeGobiernoCU08 {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "RISK_MANAGER",
                "COMPLIANCE_MANAGER",
                "COMPLIANCE_ANALYST",
                "AUDITOR_READONLY",
                "SUPPORT_AGENT"
            })
    @DisplayName("Dado un rol duplicado · Cuando alguien lo asigna · Entonces 403 y no se escribe nada")
    void unDuplicadoNoSeAsigna(String codigo) {
        enTransaccionQueSeDeshace(() -> {
            UUID destinatario = operador();
            UUID rol = rolLlamado(codigo);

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
            UUID rol = rolLlamado("SUPPORT_AGENT");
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
    @DisplayName("Los originales se siguen ofreciendo; los duplicados no, y FINANCE_MANAGER si (D-8)")
    void queSeOfrece() {
        for (String codigo : new String[] {"SOPORTE", "OFICIAL_CUMPLIMIENTO", "FINANCE_MANAGER", "SUPER_ADMIN"}) {
            assertThat(RolesParaPersonalInterno.admiteAsignacionNueva(codigo, "GLOBAL"))
                    .isTrue();
        }
        assertThat(RolesParaPersonalInterno.admiteAsignacionNueva("SUPPORT_AGENT", "GLOBAL"))
                .isFalse();
        // El que ya lo tiene sigue siendo personal: no pierde los codigos de respaldo ni nada de lo suyo.
        assertThat(RolesParaPersonalInterno.admite("SUPPORT_AGENT", "GLOBAL")).isTrue();
    }
}
