package bo.aportaya.publicidad.socios.dominio;

import java.util.Map;

/**
 * Para que se abre un documento reservado (CU-143). Es un tipo y no un texto: quien lo tiene ya lo valido, y el rastro no
 * puede quedar con espacios o signos sueltos en lugar de un motivo. El largo se mide despues de recortar.
 */
public record MotivoDeApertura(String texto) {

    private static final int LETRAS_MINIMAS = 10;
    private static final int LARGO_MAXIMO = 200;
    /** Espacios, invisibles, y los rellenos del coreano: Unicode los cuenta como letras y no se ven. */
    private static final String EN_BLANCO = "[\\p{Z}\\p{C}\\x{115F}\\x{1160}\\x{3164}\\x{FFA0}]+";

    public MotivoDeApertura {
        texto = texto == null ? "" : texto.replaceAll(EN_BLANCO, " ").strip();
        if (texto.codePoints().filter(Character::isLetterOrDigit).count() < LETRAS_MINIMAS
                || texto.length() > LARGO_MAXIMO) {
            throw new ErrorDeSocio(
                    400,
                    "AP-VAL-01",
                    "Escribi para que lo abris: al menos 10 letras y hasta 200 caracteres.",
                    Map.of("campo", "motivo"));
        }
    }
}
