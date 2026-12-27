package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.CodigoDeComprobacion;
import bo.aportaya.nucleofinanciero.dominio.puertos.DibujanteDeQr;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El QR con ZXing (ADR-097). El codigo va despues del {@code #}: un navegador no manda esa parte al servidor, asi que no
 * queda en los registros de acceso de nadie (regla 90.2.2).
 *
 * <p>Sin direccion configurada el QR lleva solo el codigo, que igual se puede escribir a mano en la pagina.
 */
@Component
public class DibujanteDeQrZxing implements DibujanteDeQr {

    private static final int LADO = 240;
    private static final int NEGRO = 0x000000;
    private static final int BLANCO = 0xFFFFFF;

    private final String direccion;

    public DibujanteDeQrZxing(@Value("${aportaya.extracto.url-comprobacion:}") String direccion) {
        this.direccion = direccion.strip();
        if (!this.direccion.isEmpty() && !this.direccion.startsWith("https://")) {
            throw new IllegalStateException("aportaya.extracto.url-comprobacion tiene que empezar con https://");
        }
    }

    @Override
    public byte[] dibujar(CodigoDeComprobacion codigo) {
        String contenido = direccion.isEmpty() ? codigo.impreso() : direccion + "#" + codigo.impreso();
        try {
            BitMatrix matriz = new QRCodeWriter()
                    .encode(
                            contenido,
                            BarcodeFormat.QR_CODE,
                            LADO,
                            LADO,
                            Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
            var imagen = new BufferedImage(matriz.getWidth(), matriz.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < matriz.getHeight(); y++) {
                for (int x = 0; x < matriz.getWidth(); x++) {
                    imagen.setRGB(x, y, matriz.get(x, y) ? NEGRO : BLANCO);
                }
            }
            var png = new ByteArrayOutputStream();
            ImageIO.write(imagen, "png", png);
            return png.toByteArray();
        } catch (WriterException e) {
            throw new IllegalStateException("El QR del extracto no se pudo armar.", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
