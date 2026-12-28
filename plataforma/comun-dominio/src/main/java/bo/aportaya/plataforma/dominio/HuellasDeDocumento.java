package bo.aportaya.plataforma.dominio;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Resumenes con clave (HMAC-SHA256) de un {@link DocumentoNormalizado}, para comparar documentos sin guardar el numero
 * (condicion 125). La clave vive fuera de la base: con la base sola no se pueden probar numeros.
 *
 * <p>Son dos porque el mismo numero con otra extension o complemento tambien interesa: lo revisa una persona. Cada huella lleva
 * el identificador de su clave; solo se comparan las de la misma.
 *
 * <p>Sin clave no hay huellas ({@link #disponibles()} es {@code false}) y ese documento queda sin comparar, nunca por limpio. Una
 * clave corta es un error de configuracion.
 */
public final class HuellasDeDocumento {

    private static final int LARGO_MINIMO = 32;

    /** {@code completa} falta si no se conoce la extension: sin ella no se puede decir que sean iguales. */
    public record Huella(String numero, String completa, String claveId) {
        /** Da lo mismo que {@link DocumentoNormalizado#comparar}; con otra clave no se puede saber y es DISTINTO. */
        public DocumentoNormalizado.Comparacion comparar(Huella otra) {
            if (!claveId.equals(otra.claveId) || !numero.equals(otra.numero)) {
                return DocumentoNormalizado.Comparacion.DISTINTO;
            }
            return completa != null && completa.equals(otra.completa)
                    ? DocumentoNormalizado.Comparacion.IGUAL
                    : DocumentoNormalizado.Comparacion.MISMO_NUMERO;
        }

        @Override
        public String toString() {
            return "Huella[REDACTADA]";
        }
    }

    private final SecretKeySpec clave;
    private final String claveId;

    public HuellasDeDocumento(String clave) {
        if (clave == null || clave.isBlank()) {
            this.clave = null;
            this.claveId = null;
            return;
        }
        if (clave.length() < LARGO_MINIMO) {
            throw new IllegalArgumentException(
                    "La clave de las huellas de documento necesita " + LARGO_MINIMO + " caracteres o mas.");
        }
        this.clave = new SecretKeySpec(clave.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.claveId = resumir("clave").substring(0, 16);
    }

    public boolean disponibles() {
        return clave != null;
    }

    public Optional<String> claveId() {
        return Optional.ofNullable(claveId);
    }

    /** Vacio sin clave o sin numero. */
    public Optional<Huella> de(DocumentoNormalizado documento) {
        if (!disponibles() || documento.estaVacio()) {
            return Optional.empty();
        }
        String completa = documento.extension().isEmpty()
                ? null
                : resumir(
                        "completa|" + documento.numero() + "|" + documento.extension() + "|" + documento.complemento());
        return Optional.of(new Huella(resumir("numero|" + documento.numero()), completa, claveId));
    }

    private String resumir(String texto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(clave);
            return HexFormat.of().formatHex(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException imposible) {
            throw new IllegalStateException("HmacSHA256 tiene que existir en cualquier JVM", imposible);
        }
    }
}
