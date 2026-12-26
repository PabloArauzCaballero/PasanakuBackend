package bo.aportaya.plataforma.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 127 · el almacen mira el peso antes de leer, y sin peso declarado lee solo hasta el tope. */
class PesoAntesDeLeerTest {

    private static final int TOPE = (int) AmbitoArchivo.PERFIL.tamanoMaximo();

    /** Nada de aca llega al almacen: todo se rechaza antes. */
    private final AlmacenS3Adaptador almacen =
            new AlmacenS3Adaptador("http://127.0.0.1:1", "prueba", "prueba-sintetica", "prueba");

    @Test
    @DisplayName("un byte pasado y declarado: se rechaza sin leer ni un byte")
    void declaradoDeMas() {
        assertThat(leidosAlRechazar(TOPE + 1, TOPE + 1, "pesa mas")).isZero();
    }

    @Test
    @DisplayName("sin declarar el peso: se corta en el tope mas uno, por grande que sea")
    void sinDeclarar() {
        assertThat(leidosAlRechazar(TOPE * 3, -1, "pesa mas")).isEqualTo(TOPE + 1);
        assertThat(leidosAlRechazar(TOPE * 3, 0, "pesa mas")).isEqualTo(TOPE + 1);
    }

    @Test
    @DisplayName("declarado de menos: igual se corta en el tope mas uno")
    void declaradoDeMenos() {
        assertThat(leidosAlRechazar(TOPE * 3, 10, "pesa mas")).isEqualTo(TOPE + 1);
    }

    @Test
    @DisplayName("justo en el limite: pasa el peso y se lo mira por su contenido")
    void justoEnElLimite() {
        assertThat(leidosAlRechazar(TOPE, TOPE, "")).isEqualTo(TOPE);
    }

    private int leidosAlRechazar(int bytes, long declarado, String motivo) {
        var flujo = new ByteArrayInputStream(new byte[bytes]);
        var destino = new DestinoDeObjeto("persona", "foto");
        assertThatThrownBy(() -> almacen.guardar(
                        new ContenidoEntrante(flujo, declarado, "foto.jpg"), AmbitoArchivo.PERFIL, destino))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining(motivo);
        return bytes - flujo.available();
    }
}
