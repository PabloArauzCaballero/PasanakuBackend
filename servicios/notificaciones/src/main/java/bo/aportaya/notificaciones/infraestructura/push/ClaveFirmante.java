package bo.aportaya.notificaciones.infraestructura.push;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

/**
 * Firma de los JWT que piden FCM (RS256, cuenta de servicio) y APNs (ES256, clave .p8). La clave llega SOLO por entorno
 * (regla 90.3.4) en PEM PKCS#8 y nunca se loguea ni se guarda en la base.
 */
final class ClaveFirmante {

    private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();

    private final PrivateKey clave;
    private final String algoritmoJava;
    private final String algoritmoJwt;

    private ClaveFirmante(PrivateKey clave, String algoritmoJava, String algoritmoJwt) {
        this.clave = clave;
        this.algoritmoJava = algoritmoJava;
        this.algoritmoJwt = algoritmoJwt;
    }

    static ClaveFirmante rs256(String pem) {
        return new ClaveFirmante(leer(pem, "RSA"), "SHA256withRSA", "RS256");
    }

    /** JWS pide R||S de 64 bytes, no DER: el formato P1363 de la JCA lo da directo. */
    static ClaveFirmante es256(String pem) {
        return new ClaveFirmante(leer(pem, "EC"), "SHA256withECDSAinP1363Format", "ES256");
    }

    String jwt(String kid, String reclamosJson) {
        String cabecera = "{\"alg\":\"" + algoritmoJwt + "\",\"typ\":\"JWT\""
                + (kid == null ? "" : ",\"kid\":\"" + kid + "\"") + "}";
        String cuerpo = b64(cabecera) + "." + b64(reclamosJson);
        try {
            Signature firma = Signature.getInstance(algoritmoJava);
            firma.initSign(clave);
            firma.update(cuerpo.getBytes(StandardCharsets.US_ASCII));
            return cuerpo + "." + B64URL.encodeToString(firma.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("no se pudo firmar el JWT del proveedor push", e);
        }
    }

    private static String b64(String json) {
        return B64URL.encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private static PrivateKey leer(String pem, String tipo) {
        String base64 = pem.replace("\\n", "\n")
                .replaceAll("-----(BEGIN|END) [A-Z ]*PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        try {
            return KeyFactory.getInstance(tipo)
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Sin el detalle: el mensaje de la JCA puede citar bytes de la clave.
            throw new IllegalStateException(
                    "la clave privada del proveedor push no es un PEM PKCS#8 " + tipo + " valido");
        }
    }
}
