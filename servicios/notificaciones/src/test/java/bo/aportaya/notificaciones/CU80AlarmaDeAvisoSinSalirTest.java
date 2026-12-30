package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ALR-16 sobre la base real: lo que la alarma cuenta como «sin salir» lo dice el envio, no la notificacion. */
class CU80AlarmaDeAvisoSinSalirTest extends BaseDeAvisoDeAcceso {

    @Test
    @DisplayName(
            "Dado un aviso de acceso cuyo correo salio · Cuando corre la alarma · Entonces no lo cuenta; en cola vencido o con los reintentos agotados, si")
    void soloLoQueNoSalio() {
        enTransaccionQueSeDeshace(() -> {
            UUID afectado = fixtura.usuario();
            fixtura.canalVerificado(
                    afectado, "CORREO", "op-" + afectado.toString().substring(0, 8) + "@ejemplo.test");
            comoServicio(() -> avisos.registrar(UUID.randomUUID(), aviso(afectado, List.of(afectado))));

            envio(afectado, "PENDIENTE");
            assertThat(sinSalir(afectado, 15)).as("todavia no paso el plazo").isEmpty();
            dsl.execute(
                    "UPDATE notificaciones.notificacion SET programada_para = now() - interval '20 minutes' WHERE usuario_id = ?",
                    afectado);
            assertThat(sinSalir(afectado, 15)).containsExactly("EN_COLA");

            envio(afectado, "ENVIADO");
            assertThat(sinSalir(afectado, 15))
                    .as("salio: no se cuenta aunque siga EN_COLA")
                    .isEmpty();

            envio(afectado, "FALLIDO");
            assertThat(sinSalir(afectado, 15))
                    .as("agotado: se cuenta sin esperar")
                    .containsExactly("FALLIDA");
        });
    }

    private static void envio(UUID usuario, String estado) {
        assertThat(dsl.execute(
                        """
                        UPDATE notificaciones.envio_notificacion v SET estado = ?
                          FROM notificaciones.notificacion n
                         WHERE n.id = v.notificacion_id AND n.usuario_id = ?
                        """,
                        estado,
                        usuario))
                .isEqualTo(1);
    }

    /** La funcion cuenta todo el sistema: se mira lo que suma con este aviso, que es el unico de la transaccion. */
    private static List<String> sinSalir(UUID usuario, int minutos) {
        assertThat(notificacionesDe(usuario)).isEqualTo(1);
        return dsl.fetch("SELECT estado FROM aportes.fn_ops_avisos_de_seguridad_sin_salir(?)", minutos)
                .getValues("estado", String.class);
    }
}
