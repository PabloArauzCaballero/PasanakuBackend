package bo.aportaya.plataforma.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El ambito CHAT (MKT Ola 3, CU-152): el tipo se decide por los primeros bytes, nunca por la extension. Correcto
 * (cada formato admitido), limite (los topes exactos de 10 MB y 5 MB) e invalido (un ejecutable renombrado, un MP4 de
 * video, lo que pasa del tope). Las firmas son las de cada formato; los bytes son SINTETICOS.
 */
class AmbitoChatTest {

    private static final long MB = 1024L * 1024L;

    static byte[] inicio(int... bytes) {
        byte[] b = new byte[TipoPorContenido.BYTES_A_MIRAR];
        for (int i = 0; i < bytes.length; i++) {
            b[i] = (byte) bytes[i];
        }
        return b;
    }

    static byte[] ascii(String a, int desde, byte[] destino) {
        byte[] t = a.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(t, 0, destino, desde, t.length);
        return destino;
    }

    @Test
    @DisplayName("correcto: reconoce JPEG, PNG, WebP, M4A, AAC (ADTS) y Ogg por su contenido, y CHAT los admite")
    void reconoce() {
        byte[] webp = ascii("WEBP", 8, ascii("RIFF", 0, inicio()));
        byte[] m4a = ascii("M4A ", 8, ascii("ftyp", 4, inicio()));
        byte[] ogg = ascii("OggS", 0, inicio());
        assertThat(TipoPorContenido.detectar(inicio(0xFF, 0xD8, 0xFF, 0xE0))).isEqualTo("image/jpeg");
        assertThat(TipoPorContenido.detectar(inicio(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
                .isEqualTo("image/png");
        assertThat(TipoPorContenido.detectar(webp)).isEqualTo("image/webp");
        assertThat(TipoPorContenido.detectar(m4a)).isEqualTo("audio/mp4");
        assertThat(TipoPorContenido.detectar(inicio(0xFF, 0xF1, 0x50, 0x80))).isEqualTo("audio/aac");
        assertThat(TipoPorContenido.detectar(inicio(0xFF, 0xF9, 0x50, 0x80))).isEqualTo("audio/aac");
        assertThat(TipoPorContenido.detectar(ogg)).isEqualTo("audio/ogg");
        for (String t : new String[] {"image/jpeg", "image/png", "image/webp", "audio/mp4", "audio/aac", "audio/ogg"}) {
            AmbitoArchivo.CHAT.exigirTipoAdmitido(t);
        }
    }

    @Test
    @DisplayName("limite: una imagen de 10 MB exactos y un audio de 5 MB exactos entran; un byte mas, no")
    void topes() {
        AmbitoArchivo.CHAT.exigirQueQuepa(10 * MB, "image/jpeg");
        AmbitoArchivo.CHAT.exigirQueQuepa(5 * MB, "audio/ogg");
        assertThat(AmbitoArchivo.CHAT.tamanoMaximoPara("audio/mp4")).isEqualTo(5 * MB);
        assertThat(AmbitoArchivo.CHAT.tamanoMaximoPara("image/webp")).isEqualTo(10 * MB);
        assertThatThrownBy(() -> AmbitoArchivo.CHAT.exigirQueQuepa(10 * MB + 1, "image/png"))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> AmbitoArchivo.CHAT.exigirQueQuepa(5 * MB + 1, "audio/aac"))
                .isInstanceOf(ErrorDeDominio.class);
        assertThat(AmbitoArchivo.PERFIL.tamanoMaximoPara("image/png"))
                .as("los demas ambitos no cambian")
                .isEqualTo(AmbitoArchivo.PERFIL.tamanoMaximo());
    }

    @Test
    @DisplayName("invalido: un ejecutable renombrado .jpg, un MP4 de video y un PDF no entran al chat")
    void rechaza() {
        assertThatThrownBy(() -> TipoPorContenido.detectar(ascii("MZ", 0, inicio())))
                .as("PE/EXE: «MZ»")
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> TipoPorContenido.detectar(ascii("\u007fELF", 0, inicio())))
                .isInstanceOf(ErrorDeDominio.class);
        byte[] video = ascii("isom", 8, ascii("ftyp", 4, inicio()));
        assertThatThrownBy(() -> TipoPorContenido.detectar(video)).isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> TipoPorContenido.detectar(inicio(0xFF, 0xFB, 0x90, 0x00)))
                .as("MP3 no es AAC")
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> AmbitoArchivo.CHAT.exigirTipoAdmitido("application/pdf"))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> AmbitoArchivo.CHAT.exigirQueQuepa(0, "image/png"))
                .isInstanceOf(ErrorDeDominio.class);
    }
}
