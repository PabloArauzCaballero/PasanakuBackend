package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-80 · el mismo cambio se le cuenta distinto a quien le paso y a quien lo controla. */
class CU80TextoDelAvisoDeAccesoTest extends BaseDeAvisoDeAcceso {

    @Test
    @DisplayName(
            "Dado un cambio de acceso de un operador · Cuando se avisa al afectado y a cumplimiento · Entonces al afectado le dice que cambió su acceso y a cumplimiento que cambió el de otra persona, sin nombrarla")
    void cadaUnoSuTexto() {
        enTransaccionQueSeDeshace(() -> {
            UUID afectado = fixtura.usuario();
            UUID oficial = fixtura.usuario();
            for (UUID persona : List.of(afectado, oficial)) {
                fixtura.canalVerificado(
                        persona, "CORREO", "op-" + persona.toString().substring(0, 8) + "@ejemplo.test");
            }

            comoServicio(() -> avisos.registrar(UUID.randomUUID(), aviso(afectado, List.of(afectado, oficial))));

            assertThat(resumenDe(afectado))
                    .startsWith("Cambió tu acceso")
                    .contains("rol asignado")
                    .doesNotContain("otra persona");
            assertThat(resumenDe(oficial))
                    .startsWith("Cambió el acceso de otra persona del equipo")
                    .contains("Bitácora de accesos")
                    .doesNotContain(afectado.toString());
        });
    }

    private static String resumenDe(UUID usuario) {
        return (String)
                dsl.fetchValue("SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario);
    }
}
