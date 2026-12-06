package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-152 · limite de envio por persona (C8) contado en la base: 30 mensajes y 10 adjuntos por minuto. */
class CU152LimiteDeEnvioTest extends BaseDelChat {

    @Test
    @DisplayName(
            "Dada una persona que ya envió 30 mensajes en el último minuto · Cuando envía otro · Entonces recibe 429"
                    + " AP-CU152-05")
    void treintaYUno() {
        UUID cliente = usuario();
        UUID c = conversacion(cliente, usuario());
        for (int i = 0; i < 30; i++) {
            enviarTexto(c, cliente, "mensaje " + i);
            reloj.avanzar(Duration.ofSeconds(1));
        }

        assertThatThrownBy(() -> enviarTexto(c, cliente, "el 31"))
                .isInstanceOf(ErroresDelChat.LimiteDeEnvio.class)
                .satisfies(e -> {
                    assertThat(codigo(e)).isEqualTo("AP-CU152-05");
                    assertThat(((ErroresDelChat.LimiteDeEnvio) e).reintentarEn())
                            .as("Retry-After: hasta que el primero salga de la ventana")
                            .isEqualTo(Duration.ofSeconds(30));
                });
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", c))
                .isEqualTo(30);
        reloj.avanzar(Duration.ofSeconds(31));
        assertThat(enviarTexto(c, cliente, "ya puedo")).isNotNull();
    }

    @Test
    @DisplayName("rechaza el adjunto 11 del minuto (AP-CU152-05); el reintento de un mensaje ya guardado no cuenta")
    void adjuntosYReintento() {
        UUID cliente = usuario();
        UUID c = conversacion(cliente, usuario());
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0};
        for (int i = 0; i < 10; i++) {
            cuAdjuntos.subir(c, new ArchivoSubido(4, jpeg), null, como(cliente));
        }
        assertThatThrownBy(() -> cuAdjuntos.subir(c, new ArchivoSubido(4, jpeg), null, como(cliente)))
                .isInstanceOf(ErroresDelChat.LimiteDeEnvio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU152-05"));

        var m = texto("idempotente");
        cu152.enviarComo(c, m, como(cliente));
        for (int i = 0; i < 29; i++) {
            enviarTexto(c, cliente, "relleno " + i);
        }
        assertThat(cu152.enviarComo(c, m, como(cliente)).repetido())
                .as("el reintento devuelve el mismo mensaje aunque la persona este en el tope")
                .isTrue();
    }
}
