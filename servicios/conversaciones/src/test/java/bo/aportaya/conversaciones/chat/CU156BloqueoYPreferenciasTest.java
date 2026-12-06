package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.chat.Silencio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-156 contra PostgreSQL real. */
class CU156BloqueoYPreferenciasTest extends BaseDelChat {

    @Test
    @DisplayName(
            "Dado un socio que bloqueó una conversación · Cuando el cliente intenta desbloquearla · Entonces recibe"
                    + " 409 AP-CU156-01 y sigue bloqueada")
    void cadaLadoSuBloqueo() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        var bloqueada = cu156.bloquear(c, como(atencion));
        cu156.bloquear(c, como(atencion));

        assertThat(bloqueada.bloqueadaPorMi()).isTrue();
        assertThatThrownBy(() -> cu156.desbloquear(c, como(cliente)))
                .isInstanceOf(ErroresDelChat.Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU156-01"));
        assertThat(cu151.ver(c, como(cliente)).bloqueadaPorElOtroLado()).isTrue();
        assertThat(eventos(c, "CONVERSACION_ACTUALIZADA"))
                .as("bloquear dos veces: un evento")
                .isEqualTo(1);
        assertThatThrownBy(() -> cu152.enviarComo(c, texto("hola"), como(atencion)))
                .as("bloquear impide enviar a los dos lados")
                .isInstanceOf(ErroresDelChat.Conflicto.class);

        assertThat(cu156.desbloquear(c, como(atencion)).bloqueadaPorMi()).isFalse();
        assertThat(eventos(c, "CONVERSACION_ACTUALIZADA")).isEqualTo(2);
        assertThat(cu152.enviarComo(c, texto("ya podemos"), como(cliente)).secuencia())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un cliente con el visto apagado en todas sus conversaciones · Cuando el socio lee sus mensajes ·"
            + " Entonces el cliente no recibe VISTO y el socio tampoco ve cuándo lee el cliente")
    void vistoReciproco() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        enviarTexto(c, cliente, "¿a que hora abren?");
        enviarTexto(c, atencion, "a las 8");
        assertThat(cu156.apagarVistoGlobal(true, como(cliente))).isTrue();
        assertThat(cu156.vistoGlobalApagado(como(cliente))).isTrue();
        dslFixtura.execute(
                """
                UPDATE conversaciones.participante_conversacion SET ultima_secuencia_entregada = 2,
                ultima_secuencia_leida = 2 WHERE conversacion_id = ?""",
                c);

        var delCliente =
                cu152.listar(c, null, null, 10, como(cliente)).elementos().getFirst();
        var delSocio =
                cu152.listar(c, null, null, 10, como(atencion)).elementos().getLast();
        assertThat(delCliente.esMio()).isTrue();
        assertThat(delCliente.entregado()).isTrue();
        assertThat(delCliente.visto()).as("el cliente no ve VISTO").isFalse();
        assertThat(delSocio.esMio()).isTrue();
        assertThat(delSocio.visto())
                .as("el socio tampoco ve cuando lee el cliente")
                .isFalse();

        cu156.apagarVistoGlobal(false, como(cliente));
        assertThat(cu152.listar(c, null, null, 10, como(cliente))
                        .elementos()
                        .getFirst()
                        .visto())
                .as("con el visto encendido de los dos lados, se ve")
                .isTrue();
    }

    @Test
    @DisplayName("Dado un participante que pide silenciar por dos días · Cuando envía la preferencia · Entonces recibe"
            + " 422 AP-CU156-02")
    void silencioInvalido() {
        UUID cliente = usuario();
        UUID c = conversacion(cliente, usuario());

        assertThatThrownBy(() -> cu156.preferencias(c, "DOS_DIAS", null, como(cliente)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU156-02"));
        var ocho = cu156.preferencias(c, "OCHO_HORAS", true, como(cliente));
        assertThat(ocho.silencio()).isEqualTo(Silencio.OCHO_HORAS);
        assertThat(ocho.silenciadaHasta()).isEqualTo(ahora().plusHours(8));
        assertThat(ocho.vistoDesactivado()).isTrue();
        assertThat(cu156.preferencias(c, "SIEMPRE", null, como(cliente)).silencio())
                .isEqualTo(Silencio.SIEMPRE);
        var ninguno = cu156.preferencias(c, "NINGUNO", null, como(cliente));
        assertThat(ninguno.silencio()).isEqualTo(Silencio.NINGUNO);
        assertThat(ninguno.vistoDesactivado())
                .as("lo que no se manda no cambia")
                .isTrue();
    }

    @Test
    @DisplayName("rechaza bloquear o cambiar preferencias en una conversacion ajena (404) y a VENTAS (404, R-CHT-04 no"
            + " se toca)")
    void ajena() {
        UUID c = conversacion(usuario(), usuario());
        UUID extrano = usuario();
        long version = contar("SELECT ultima_version FROM conversaciones.conversacion WHERE id = ?", c);
        assertThatThrownBy(() -> cu156.bloquear(c, como(extrano))).isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu156.preferencias(c, "OCHO_HORAS", null, como(extrano)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThat(contar("SELECT ultima_version FROM conversaciones.conversacion WHERE id = ?", c))
                .isEqualTo((int) version);
    }
}
