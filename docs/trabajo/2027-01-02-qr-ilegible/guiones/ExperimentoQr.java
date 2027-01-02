import com.google.zxing.*;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/** Codigos sinteticos con semilla fija, dibujados igual que DibujanteDeQrZxing; cuenta cuales no se leen y como. */
public class ExperimentoQr {
    static final String ALFABETO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

    static BufferedImage dibujar(String contenido, int lado, ErrorCorrectionLevel nivel) throws Exception {
        BitMatrix m = new QRCodeWriter()
                .encode(contenido, BarcodeFormat.QR_CODE, lado, lado, Map.of(EncodeHintType.ERROR_CORRECTION, nivel));
        var img = new BufferedImage(m.getWidth(), m.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < m.getHeight(); y++)
            for (int x = 0; x < m.getWidth(); x++) img.setRGB(x, y, m.get(x, y) ? 0x000000 : 0xFFFFFF);
        return img;
    }

    static String leer(BufferedImage img, String modo) {
        var fuente = new BufferedImageLuminanceSource(img);
        var pistas = new EnumMap<DecodeHintType, Object>(DecodeHintType.class);
        if (modo.equals("try_harder")) pistas.put(DecodeHintType.TRY_HARDER, true);
        if (modo.equals("puro")) pistas.put(DecodeHintType.PURE_BARCODE, true);
        var bits = new BinaryBitmap(
                modo.equals("histograma") ? new GlobalHistogramBinarizer(fuente) : new HybridBinarizer(fuente));
        try {
            return modo.equals("solo_qr") || modo.equals("puro")
                    ? new QRCodeReader().decode(bits, pistas).getText()
                    : new MultiFormatReader().decode(bits, pistas).getText();
        } catch (Exception e) {
            return "NO:" + e.getClass().getSimpleName();
        }
    }

    public static void main(String[] args) throws Exception {
        long semilla = 20270102L;
        int cuantos = Integer.parseInt(args[0]);
        var azar = new Random(semilla);
        String[] modos = {"prueba", "try_harder", "puro", "solo_qr", "histograma"};
        var fallos = new LinkedHashMap<String, Integer>();
        var guardados = new ArrayList<String>();
        new File("fallos").mkdirs();
        for (int i = 0; i < cuantos; i++) {
            var s = new StringBuilder();
            for (int j = 0; j < 20; j++) s.append(ALFABETO.charAt(azar.nextInt(32)));
            String impreso = s.substring(0, 5) + "-" + s.substring(5, 10) + "-" + s.substring(10, 15) + "-" + s.substring(15);
            for (String contenido : List.of(impreso, "https://sitio.example/comprobar-extracto#" + impreso)) {
                String forma = contenido.startsWith("https") ? "url" : "solo";
                var img = dibujar(contenido, 240, ErrorCorrectionLevel.M);
                if (leer(img, "prueba").equals(contenido)) continue;
                var detalle = new StringBuilder("i=" + i + " forma=" + forma + " codigo=" + impreso);
                for (String modo : modos) {
                    boolean bien = leer(img, modo).equals(contenido);
                    detalle.append(' ').append(modo).append('=').append(bien ? "lee" : "falla");
                    if (!bien) fallos.merge(forma + "/" + modo, 1, Integer::sum);
                }
                for (int lado : new int[] {480, 960})
                    detalle.append(" lado" + lado + "=")
                            .append(leer(dibujar(contenido, lado, ErrorCorrectionLevel.M), "prueba").equals(contenido) ? "lee" : "falla");
                if (guardados.size() < 60) {
                    ImageIO.write(img, "png", new File("fallos/" + forma + "-" + i + ".png"));
                    guardados.add(detalle.toString());
                }
            }
        }
        System.out.println("semilla=" + semilla + " codigos=" + cuantos + " fallos=" + fallos);
        guardados.forEach(System.out::println);
    }
}
