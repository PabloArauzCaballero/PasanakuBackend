package bo.aportaya.entregas.dominio;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que la persona confirma al decir donde cobra: ELLA, ESTA cuenta y ESTE acto. {@code identidad} firma la {@link #huella()} y
 * aca se rehace con lo que se va a hacer. La forma es la de los pagos, y el texto y el algoritmo son un contrato
 * (contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json): el importe va en cero porque no se mueve plata.
 *
 * @param destinoId resume la cuenta con la pimienta del servicio: no dice el numero ni deja probarlo
 */
public record LigaduraDeCuenta(UUID usuarioId, UUID destinoId, String moneda, String clave) {

    public static final String PROPOSITO = "CUENTA_DESTINO";
    public static final String MONTO = "0.00";

    /** La clave de un registro que no es la revision de una rechazada. */
    public static final String REGISTRAR = "registrar";

    private static final String VERSION = "cuenta-destino-v1";

    /** Registrar esta cuenta: otro numero, banco, tipo o moneda es otro destino. {@code hashDelNumero} ya lleva la pimienta. */
    public static LigaduraDeCuenta deRegistro(
            UUID usuarioId, String hashDelNumero, String entidad, String tipo, String moneda) {
        String texto = String.join("|", "destino", VERSION, "registrar", hashDelNumero, tipo, moneda, entidad);
        return new LigaduraDeCuenta(usuarioId, identificador(texto), moneda, REGISTRAR);
    }

    /**
     * Volver a pedir la cuenta que rechazo {@code decision}: un codigo vale para ESE rechazo. Si la rechazan otra vez, hay que
     * confirmar de nuevo.
     */
    public LigaduraDeCuenta revisarTras(String decision) {
        return new LigaduraDeCuenta(usuarioId, destinoId, moneda, claveDeRevision(decision));
    }

    public static String claveDeRevision(String decision) {
        return "revisar-tras:" + (decision == null ? "ninguna" : decision);
    }

    /** Cobrar en esta cuenta en vez de {@code anterior}: si mientras tanto cambio la principal, hay que confirmar de nuevo. */
    public static LigaduraDeCuenta dePrincipal(UUID usuarioId, UUID cuentaId, Optional<UUID> anterior, String moneda) {
        return new LigaduraDeCuenta(
                usuarioId,
                cuentaId,
                moneda,
                "principal-en-vez-de:" + anterior.map(UUID::toString).orElse("ninguna"));
    }

    public String huella() {
        return HexFormat.of()
                .formatHex(sha256(
                        String.join("|", VERSION, usuarioId.toString(), destinoId.toString(), MONTO, moneda, clave)));
    }

    /** Los primeros 128 bits de SHA-256, con las marcas de un UUID de version 8 (RFC 9562, uso propio). */
    private static UUID identificador(String texto) {
        var bytes = ByteBuffer.wrap(sha256(texto));
        long alto = (bytes.getLong() & 0xFFFFFFFFFFFF0FFFL) | 0x0000000000008000L;
        long bajo = (bytes.getLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(alto, bajo);
    }

    private static byte[] sha256(String texto) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }
}
