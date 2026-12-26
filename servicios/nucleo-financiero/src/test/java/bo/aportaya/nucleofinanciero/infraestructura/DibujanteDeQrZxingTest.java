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

    @Test
    @DisplayName("sin direccion lleva el codigo solo; una que no es https no arranca")
    void sinDireccion() throws Exception {
        assertThat(leer(new DibujanteDeQrZxing(" ").dibujar(CODIGO))).isEqualTo(CODIGO.impreso());
        assertThatThrownBy(() -> new DibujanteDeQrZxing("http://sitio.example"))
                .isInstanceOf(IllegalStateException.class);
    }
}
