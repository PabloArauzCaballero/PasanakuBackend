package bo.aportaya.cumplimiento.cribados.dominio;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo.Coincidente;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * R-UIF-23 · el resumen de con que coincidio una persona y con que datos suyos: sirve para saber si mas adelante coincide
 * EXACTAMENTE lo mismo, sin guardar nombres ni documentos. Va con una clave que no esta en la base: sin ella no se puede probar
 * a quien corresponde.
 *
 * <p>Sin clave configurada no hay huella, y entonces ninguna decision anterior se reutiliza: todo se revisa de nuevo.
 */
public final class HuellaDeCoincidencias {

    private static final String ALGORITMO = "HmacSHA256";

    private final Optional<SecretKeySpec> clave;

    public HuellaDeCoincidencias(String clave) {
        int minimo = mac().getMacLength();
        if (clave != null && !clave.isBlank() && clave.length() < minimo) {
            throw new IllegalArgumentException(
                    "La clave de la huella de coincidencias lleva " + minimo + " caracteres o mas");
        }
        this.clave = clave == null || clave.isBlank()
                ? Optional.empty()
                : Optional.of(new SecretKeySpec(clave.getBytes(StandardCharsets.UTF_8), ALGORITMO));
    }

    public Optional<String> de(NombreNormalizado nombre, LocalDate nacimiento, List<Coincidente> coincidentes) {
        if (coincidentes.isEmpty()) {
            return Optional.empty();
        }
        String registros =
                coincidentes.stream().map(HuellaDeCoincidencias::texto).sorted().collect(Collectors.joining("\n"));
        String todo = nombre.valor() + "|" + Objects.toString(nacimiento, "") + "\n" + registros;
        return clave.map(k -> resumir(k, todo));
    }

    /** Los nombres normalizados son letras, numeros y espacios: «|» no puede aparecer adentro. */
    private static String texto(Coincidente c) {
        var d = c.registro().documento();
        return String.join(
                "|",
                c.registro().nombre().valor(),
                Objects.toString(d.numero(), ""),
                Objects.toString(d.extension(), ""),
                Objects.toString(d.complemento(), ""),
                Objects.toString(c.registro().nacimiento(), ""),
                c.documento().name(),
                c.fuerza().name());
    }

    private static String resumir(SecretKeySpec clave, String texto) {
        try {
            Mac mac = mac();
            mac.init(clave);
            return HexFormat.of().formatHex(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException e) {
            throw new IllegalStateException("No se pudo resumir la coincidencia", e);
        }
    }

    private static Mac mac() {
        try {
            return Mac.getInstance(ALGORITMO);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Falta " + ALGORITMO, e);
        }
    }
}
