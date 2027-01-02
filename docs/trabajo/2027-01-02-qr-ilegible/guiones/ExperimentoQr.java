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

    static BufferedImage dibujar(String contenido, int mascara) throws Exception {
        BitMatrix m = new QRCodeWriter()
                .encode(
                        contenido,
                        BarcodeFormat.QR_CODE,
                        240,
                        240,
                        Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.QR_MASK_PATTERN, mascara));
        var img = new BufferedImage(m.getWidth(), m.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < m.getHeight(); y++)
            for (int x = 0; x < m.getWidth(); x++) img.setRGB(x, y, m.get(x, y) ? 0x000000 : 0xFFFFFF);
        return img;
    }

    /** Algo parecido a una foto: mas grande, girada y suavizada. */
    static BufferedImage foto(BufferedImage qr) {
        var img = new BufferedImage(900, 900, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, 900, 900);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.rotate(Math.toRadians(7), 450, 450);
        g.drawImage(qr, 90, 90, 720, 720, null);
        g.dispose();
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
        int nBien = 0, nMal = 0, fotoBien = 0, fotoMal = 0, fotoArreglada = 0, sinMascara = 0;
        var primeras = new TreeMap<Integer, Integer>();
        for (int i = 0; i < cuantos; i++) {
            var s = new StringBuilder();
            for (int j = 0; j < 20; j++) s.append(ALFABETO.charAt(azar.nextInt(32)));
            String impreso = s.substring(0, 5) + "-" + s.substring(5, 10) + "-" + s.substring(10, 15) + "-" + s.substring(15);
            for (String contenido : List.of(impreso, "https://sitio.example/comprobar-extracto#" + impreso)) {
                String forma = contenido.startsWith("https") ? "url" : "solo";
                var img = dibujar(contenido, 240, ErrorCorrectionLevel.M);
                if (leer(img, "prueba").equals(contenido)) {
                    if (nBien < 500) {
                        nBien++;
                        if (leer(foto(img), "try_harder").equals(contenido)) fotoBien++;
                    }
                    continue;
                }
                nMal++;
                if (leer(foto(img), "try_harder").equals(contenido)) fotoMal++;
                int primera = -1;
                for (int mascara = 0; mascara < 8 && primera < 0; mascara++) {
                    var otra = dibujar(contenido, mascara);
                    if (leer(otra, "prueba").equals(contenido)) {
                        primera = mascara;
                        if (leer(foto(otra), "try_harder").equals(contenido)) fotoArreglada++;
                    }
                }
                if (primera < 0) sinMascara++;
                else primeras.merge(primera, 1, Integer::sum);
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
        System.out.println("mascaras: sinNinguna=" + sinMascara + " primeraQueSirve=" + primeras);
        System.out.println("foto girada 7 grados x3: fallidos " + fotoMal + "/" + nMal + " · sanos " + fotoBien + "/" + nBien
                + " · fallidos con otra mascara " + fotoArreglada + "/" + nMal);
        System.out.println("semilla=" + semilla + " codigos=" + cuantos + " fallos=" + fallos);
        guardados.forEach(System.out::println);
    }
}
