package bo.aportaya.plataforma.web.idempotencia;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.UnaryOperator;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * La huella de un pedido: metodo, ruta, consulta y cuerpo. Con llave ({@code aportaya.idempotencia.llave-de-huella}) lo
 * guardado es un HMAC y no el resumen a secas; sin llave, SHA-256.
 */
final class HuellaDeLaPeticion {

    private static final String PARA_QUE = "aportaya.idempotencia.huella";

    private final UnaryOperator<byte[]> sello;

    HuellaDeLaPeticion(String llave) {
        if (llave == null || llave.isBlank()) {
            sello = UnaryOperator.identity();
            return;
        }
        // La llave que declara el servicio puede servir a otra cosa: de ella se deriva una propia de la huella.
        byte[] propia = hmac(llave.getBytes(StandardCharsets.UTF_8), PARA_QUE.getBytes(StandardCharsets.UTF_8));
        sello = resumen -> hmac(propia, resumen);
    }

    /** Otra ruta con la misma clave es otra peticion. */
    String de(HttpServletRequest peticion, byte[] cuerpo) {
        MessageDigest resumen = resumen();
        resumen.update(cabezaDe(peticion));
        resumen.update(cuerpo);
        return cerrar(resumen);
    }

    /** Cada parte aporta su nombre, su largo y el resumen de su contenido, en el orden en que llego. */
    String dePartes(HttpServletRequest peticion) throws IOException, ServletException {
        MessageDigest resumen = resumen();
        resumen.update(cabezaDe(peticion));
        byte[] tramo = new byte[8192];
        for (Part parte : peticion.getParts()) {
            MessageDigest contenido = resumen();
            try (var flujo = parte.getInputStream()) {
                for (int n = flujo.read(tramo); n >= 0; n = flujo.read(tramo)) {
                    contenido.update(tramo, 0, n);
                }
            }
            resumen.update((parte.getName() + "\n" + parte.getSize() + "\n").getBytes(StandardCharsets.UTF_8));
            resumen.update(contenido.digest());
        }
        return cerrar(resumen);
    }

    private String cerrar(MessageDigest resumen) {
        return HexFormat.of().formatHex(sello.apply(resumen.digest()));
    }

    private static byte[] cabezaDe(HttpServletRequest peticion) {
        String cabeza = peticion.getMethod() + " " + peticion.getRequestURI() + "?"
                + (peticion.getQueryString() == null ? "" : peticion.getQueryString()) + "\n";
        return cabeza.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] hmac(byte[] llave, byte[] dato) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(llave, "HmacSHA256"));
            return mac.doFinal(dato);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 no disponible", e);
        }
    }

    static MessageDigest resumen() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
