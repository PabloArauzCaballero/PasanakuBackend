package bo.aportaya.nucleofinanciero.dominio;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.UUID;

/**
 * A quien (y por que) va la plata que alguien confirma con su segundo factor, resumido en un identificador. Ocupa el lugar del
 * destino en la {@link LigaduraDeRetiro}: si cambia el QR, la cuenta que recibe, la publicacion o el negocio, cambia el
 * identificador y la evidencia deja de valer.
 */
public final class DestinoDeConfirmacion {

    private DestinoDeConfirmacion() {}

    /** Este QR y esta cuenta que cobra. */
    public static UUID dePagoQr(UUID qrId, UUID cuentaQueCobra) {
        return resumir(Proposito.PAGO_QR, qrId.toString(), cuentaQueCobra.toString());
    }

    /** La cuenta que recibe, ya resuelta: si el alias pasa a otra persona, el identificador es otro. */
    public static UUID deTransferencia(UUID cuentaQueRecibe) {
        return resumir(Proposito.TRANSFERENCIA, cuentaQueRecibe.toString());
    }

    /** Esta publicacion y este negocio; sin socio, «-». */
    public static UUID deCompra(UUID publicacionId, Optional<UUID> socioId) {
        return resumir(
                Proposito.COMPRA,
                publicacionId.toString(),
                socioId.map(UUID::toString).orElse("-"));
    }

    /**
     * Este banco y este numero, para un cambio de la cuenta del negocio. Lo calcula tambien quien pide el codigo, con lo que se
     * escribio en el formulario y sin espacios en los extremos: el numero no viaja a identidad.
     */
    public static UUID deCuentaDelNegocio(String entidadFinanciera, String numeroCuenta) {
        return resumir(Proposito.CAMBIO_CUENTA, entidadFinanciera.strip(), numeroCuenta);
    }

    /** Los primeros 128 bits de SHA-256, con las marcas de un UUID de version 8 (RFC 9562, uso propio). */
    private static UUID resumir(Proposito proposito, String... partes) {
        try {
            String texto = "destino|" + proposito.version() + "|" + String.join("|", partes);
            var bytes = ByteBuffer.wrap(
                    MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
            long alto = (bytes.getLong() & 0xFFFFFFFFFFFF0FFFL) | 0x0000000000008000L;
            long bajo = (bytes.getLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
            return new UUID(alto, bajo);
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("SHA-256 no disponible", imposible);
        }
    }
}
