package bo.aportaya.entregas.dominio;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * CU-18 · una cuenta destino tal como la mira el operador que la decide. La {@link #huella()} dice que se decide sobre lo mismo que se
 * miro: cambia con cualquier dato de la cuenta, con su estado y con la decision que se revisa, asi que una cuenta corregida, rechazada
 * y vuelta a corregir con los datos del principio tampoco es la misma.
 *
 * @param hashDelNumero lleva la pimienta del servicio: con el dentro, la huella no deja probar ni el numero ni el titular
 */
public record CuentaPorDecidir(
        UUID id,
        UUID titularId,
        String hashDelNumero,
        String numeroEnmascarado,
        String entidad,
        String tipo,
        String moneda,
        String titularNombre,
        String titularDocumento,
        String estado,
        String verificacionRef) {

    private static final String VERSION = "cuenta-por-decidir-v1";

    /** SHA-256 en hexadecimal. Cada dato va con su largo: el banco lo escribe la persona y no puede correr el limite de otro. */
    public String huella() {
        try {
            var resumen = MessageDigest.getInstance("SHA-256");
            for (String dato : new String[] {
                VERSION,
                id.toString(),
                titularId.toString(),
                hashDelNumero,
                numeroEnmascarado,
                entidad,
                tipo,
                moneda,
                titularNombre,
                titularDocumento,
                estado,
                verificacionRef == null ? "" : verificacionRef
            }) {
                byte[] bytes = dato.getBytes(StandardCharsets.UTF_8);
                resumen.update(
                        ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                resumen.update(bytes);
            }
            return HexFormat.of().formatHex(resumen.digest());
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }
}
