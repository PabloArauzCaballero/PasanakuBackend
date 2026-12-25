package bo.aportaya.nucleofinanciero.dominio;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/**
 * CU-12 · lo que el segundo factor de un pago por QR confirma como destino: ESTE QR y ESTA cuenta que cobra.
 *
 * <p>Ocupa el lugar del destino en la {@link LigaduraDeRetiro}, que es la unica evidencia que identidad liga a una persona.
 * Al derivarse de un texto propio nunca coincide con la cuenta de cobro de un retiro: la evidencia de un acto no sirve para
 * el otro.
 */
public final class DestinoDeConfirmacion {

    /** Cambiar el texto cambia el identificador: exige version nueva (regla 98.1.3). */
    private static final String VERSION = "pago-qr-v1";

    private DestinoDeConfirmacion() {}

    /** Los primeros 128 bits de SHA-256, con las marcas de un UUID de version 8 (RFC 9562, uso propio). */
    public static UUID de(UUID qrId, UUID cuentaQueCobra) {
        try {
            var bytes = ByteBuffer.wrap(MessageDigest.getInstance("SHA-256")
                    .digest((VERSION + "|" + qrId + "|" + cuentaQueCobra).getBytes(StandardCharsets.UTF_8)));
            long alto = (bytes.getLong() & 0xFFFFFFFFFFFF0FFFL) | 0x0000000000008000L;
            long bajo = (bytes.getLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
            return new UUID(alto, bajo);
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("SHA-256 no disponible", imposible);
        }
    }
}
