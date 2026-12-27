package bo.aportaya.plataforma.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 296 · los audios que graba la app: {@code M4A } en iPhone y {@code mp42} en Android (MPEG4Writer de Android 8, 11 y
 * 14, el que usa {@code record_android}). Archivos SINTETICOS con ese orden de cajas; no son grabaciones de un telefono.
 */
class AudioDeTelefonoTest {

    private static final int MB = 1024 * 1024;
    private static final String UBICACION = "GPS-16.4955-68.1336";

    static byte[] iphone(int sonido) {
        return junta(marca("M4A "), moov("soun"), caja("mdat", new byte[sonido]));
    }

    /** Android reserva lugar al principio y escribe {@code moov} al final, con la version del sistema y la ubicacion. */
    private static byte[] android(int sonido, String... pistas) {
        return junta(marca("mp42"), caja("free", new byte[400]), caja("mdat", new byte[sonido]), moov(pistas));
    }

    private static byte[] marca(String marca) {
        return caja("ftyp", (marca + "\0\0\0\0isommp42").getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] moov(String... pistas) {
        var cuerpo = new ByteArrayOutputStream();
        cuerpo.writeBytes(caja("mvhd", new byte[100]));
        cuerpo.writeBytes(caja("udta", texto(UBICACION)));
        cuerpo.writeBytes(caja("meta", texto(UBICACION)));
        for (String p : pistas) {
            byte[] hdlr = junta(new byte[8], texto(p), new byte[13]);
            cuerpo.writeBytes(caja("trak", junta(caja("tkhd", new byte[84]), caja("mdia", caja("hdlr", hdlr)))));
        }
        return caja("moov", cuerpo.toByteArray());
    }

    private static byte[] caja(String tipo, byte[] datos) {
        return ByteBuffer.allocate(8 + datos.length)
                .putInt(8 + datos.length)
                .put(texto(tipo))
                .put(datos)
                .array();
    }

    private static byte[] texto(String t) {
        return t.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] junta(byte[]... partes) {
        var b = new ByteArrayOutputStream();
        for (byte[] p : partes) {
            b.writeBytes(p);
        }
        return b.toByteArray();
    }

    private static void rechaza(String caso, byte[] datos) {
        assertThatThrownBy(() -> TipoPorContenido.detectar(datos)).as(caso).isInstanceOf(ErrorDeDominio.class);
    }

    @Test
    @DisplayName(
            "correcto y limite: iPhone y Android, de un segundo y de 5 MB exactos, entran y salen sin la ubicacion")
    void losDosTelefonos() {
        int resto = android(0, "soun").length;
        for (byte[] audio : List.of(iphone(8_000), android(8_000, "soun"), android(5 * MB - resto, "soun"))) {
            String tipo = TipoPorContenido.detectar(audio);
            assertThat(tipo).isEqualTo("audio/mp4");
            AmbitoArchivo.CHAT.exigirTipoAdmitido(tipo);
            AmbitoArchivo.CHAT.exigirQueQuepa(audio.length, tipo);
            byte[] limpio = AudioSinRastro.limpiar(audio);
            assertThat(new String(limpio, StandardCharsets.ISO_8859_1)).doesNotContain(UBICACION);
            assertThat(TipoPorContenido.detectar(limpio)).isEqualTo("audio/mp4");
        }
    }

    @Test
    @DisplayName("invalido: un video con la marca de un audio no entra, tampoco si ademas tiene sonido")
    void videoDisfrazado() {
        rechaza("video de Android", android(100, "vide"));
        rechaza("video con sonido", android(100, "vide", "soun"));
        rechaza("sonido y otra cosa", android(100, "soun", "text"));
        rechaza("video con la marca del iPhone", junta(marca("M4A "), moov("vide"), caja("mdat", new byte[9])));
        rechaza("sin pistas", android(100));
        rechaza("otra marca", junta(marca("isom"), moov("soun"), caja("mdat", new byte[9])));
        rechaza("3GPP", junta(marca("3gp4"), moov("soun"), caja("mdat", new byte[9])));
        rechaza(
                "pista sin decir de que es",
                junta(marca("mp42"), caja("moov", caja("trak", caja("mdia", caja("hdlr", new byte[4]))))));
    }

    @Test
    @DisplayName("invalido: un audio cortado en cualquier parte no entra")
    void cortado() {
        byte[] entero = android(50, "soun");
        for (int n = 12; n < entero.length; n++) {
            rechaza("cortado en " + n, Arrays.copyOf(entero, n));
        }
    }

    @Test
    @DisplayName("invalido: uno armado con miles de cajas anidadas se rechaza, no agota la pila")
    void cajasAnidadas() {
        int niveles = 100_000;
        var b = ByteBuffer.allocate(20 + 8 * niveles).put(marca("mp42"), 0, 20);
        b.putInt(0, 20);
        for (int i = niveles; i > 0; i--) {
            b.putInt(8 * i).put(texto("moov"));
        }
        rechaza("al subir", b.array());
        assertThatThrownBy(() -> AudioSinRastro.limpiar(b.array())).isInstanceOf(ErrorDeDominio.class);
    }
}
