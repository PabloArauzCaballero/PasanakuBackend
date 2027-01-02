package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.CodigoDeComprobacion;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import java.io.ByteArrayInputStream;
import java.security.SecureRandom;
import java.util.Random;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-15 · El QR se lee, y lleva solo el codigo. */
class DibujanteDeQrZxingTest {

    private static final CodigoDeComprobacion CODIGO = CodigoDeComprobacion.nuevo(new SecureRandom());

    private static String leer(byte[] png) throws Exception {
        var imagen = ImageIO.read(new ByteArrayInputStream(png));
        int ancho = imagen.getWidth();
        int alto = imagen.getHeight();
        var fuente = new RGBLuminanceSource(ancho, alto, imagen.getRGB(0, 0, ancho, alto, null, 0, ancho));
        return new MultiFormatReader()
                .decode(new BinaryBitmap(new HybridBinarizer(fuente)))
                .getText();
    }

    @Test
    @DisplayName("lleva a la pagina con el codigo despues del #, que el navegador no manda al servidor")
    void conDireccion() throws Exception {
        assertThat(leer(new DibujanteDeQrZxing("https://sitio.example/comprobar-extracto").dibujar(CODIGO)))
                .isEqualTo("https://sitio.example/comprobar-extracto#" + CODIGO.impreso());
    }

    /** Sinteticos, sacados con semilla 20270102: con la mascara por omision el lector no los encontraba. */
    @Test
    @DisplayName("los codigos que no se leian se leen, con direccion y sin ella")
    void losQueNoSeLeian() throws Exception {
        var solo = new CodigoDeComprobacion("39AJF7XPMTTV2EP3X53Y");
        var conPagina = new CodigoDeComprobacion("6KJBD3D37VMDKCRBVXY2");

        assertThat(leer(new DibujanteDeQrZxing("").dibujar(solo))).isEqualTo(solo.impreso());
        assertThat(leer(new DibujanteDeQrZxing("https://sitio.example/comprobar-extracto").dibujar(conPagina)))
                .isEqualTo("https://sitio.example/comprobar-extracto#" + conPagina.impreso());
    }

    @Test
    @DisplayName("limite: dos mil codigos con semilla fija, todos se leen")
    void muchos() throws Exception {
        var azar = new Random(20270102L);
        var sinDireccion = new DibujanteDeQrZxing("");
        var conDireccion = new DibujanteDeQrZxing("https://sitio.example/comprobar-extracto");
        for (int i = 0; i < 2000; i++) {
            var codigo = sintetico(azar);
            assertThat(leer(sinDireccion.dibujar(codigo))).isEqualTo(codigo.impreso());
            assertThat(leer(conDireccion.dibujar(codigo)))
                    .isEqualTo("https://sitio.example/comprobar-extracto#" + codigo.impreso());
        }
    }

    private static CodigoDeComprobacion sintetico(Random azar) {
        var valor = new StringBuilder(20);
        for (int i = 0; i < 20; i++) {
            valor.append("0123456789ABCDEFGHJKMNPQRSTVWXYZ".charAt(azar.nextInt(32)));
        }
        return new CodigoDeComprobacion(valor.toString());
    }

    @Test
    @DisplayName("sin direccion lleva el codigo solo; una que no es https no arranca")
    void sinDireccion() throws Exception {
        assertThat(leer(new DibujanteDeQrZxing(" ").dibujar(CODIGO))).isEqualTo(CODIGO.impreso());
        assertThatThrownBy(() -> new DibujanteDeQrZxing("http://sitio.example"))
                .isInstanceOf(IllegalStateException.class);
    }
}
