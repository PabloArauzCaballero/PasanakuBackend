package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.CodigoDeComprobacion;
import bo.aportaya.nucleofinanciero.dominio.puertos.DibujanteDeQr;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.EncodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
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
    private static final int MASCARAS = 8;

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
            BitMatrix matriz = legible(contenido);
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

    /**
     * La primera matriz que un lector corriente lee. Con la mascara que elige ZXing, cerca de 1 de cada 220 codigos dibuja
     * algo que su propio detector confunde con una esquina del QR y no lee ni una imagen perfecta; otra mascara, igual de
     * valida para la norma, si se lee. Es elegir entre ocho dibujos del mismo contenido, siempre en el mismo orden.
     */
    private static BitMatrix legible(String contenido) throws WriterException {
        BitMatrix matriz = matriz(contenido, Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        for (int mascara = 0; !seLee(matriz, contenido); mascara++) {
            if (mascara == MASCARAS) {
                throw new IllegalStateException("El QR del extracto no se pudo armar legible.");
            }
            matriz = matriz(
                    contenido,
                    Map.of(
                            EncodeHintType.ERROR_CORRECTION,
                            ErrorCorrectionLevel.M,
                            EncodeHintType.QR_MASK_PATTERN,
                            mascara));
        }
        return matriz;
    }

    private static BitMatrix matriz(String contenido, Map<EncodeHintType, ?> pistas) throws WriterException {
        return new QRCodeWriter().encode(contenido, BarcodeFormat.QR_CODE, LADO, LADO, pistas);
    }

    private static boolean seLee(BitMatrix matriz, String contenido) {
        int ancho = matriz.getWidth();
        int alto = matriz.getHeight();
        int[] pixeles = new int[ancho * alto];
        for (int y = 0; y < alto; y++) {
            for (int x = 0; x < ancho; x++) {
                pixeles[y * ancho + x] = matriz.get(x, y) ? NEGRO : BLANCO;
            }
        }
        var imagen = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(ancho, alto, pixeles)));
        try {
            return new QRCodeReader().decode(imagen).getText().equals(contenido);
        } catch (ReaderException noSeLee) {
            return false;
        }
    }
}
