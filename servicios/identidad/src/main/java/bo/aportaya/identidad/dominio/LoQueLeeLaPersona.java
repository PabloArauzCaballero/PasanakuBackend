package bo.aportaya.identidad.dominio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-134 (regla 91.4) · que lee la persona sobre la medida de su cuenta. El motivo, las evidencias y el fundamento son notas
 * de trabajo y no salen nunca; lo que sale lo escribio alguien sabiendo que lo iba a leer ella, y lo reviso otra persona.
 *
 * <p>Si el caso tiene relacion con Cumplimiento, si no se sabe o si nadie lo clasifico todavia, la respuesta es {@link #NEUTRO}
 * y la causal es {@link #SIN_CAUSAL}: los tres casos se leen igual.
 */
public final class LoQueLeeLaPersona {

    public static final String NEUTRO =
            "Tu cuenta tiene una medida de seguridad mientras la revisamos. Podes presentar tu descargo"
                    + " y las pruebas que tengas; si necesitas ayuda, escribinos por Soporte.";
    public static final String SIN_CAUSAL = "SIN_DETALLE";
    public static final int LARGO_MINIMO = 50;

    public enum Relacion {
        NINGUNA,
        TIENE,
        NO_SE_SABE
    }

    public enum Tipo {
        HECHOS,
        RAZONES
    }

    /** Lo que escribe el analista: el texto va solo cuando la relacion es {@code NINGUNA}. */
    public record Hechos(Relacion relacion, String texto) {}

    /** {@code revision} nula: todavia no la miro nadie. */
    public record Texto(
            UUID id,
            Tipo tipo,
            Relacion relacion,
            String texto,
            UUID escritoPor,
            OffsetDateTime escritoEn,
            String revision,
            String observacion,
            OffsetDateTime revisadoEn) {
        public boolean aprobado() {
            return "APROBADO".equals(revision);
        }

        public boolean porRevisar() {
            return revision == null;
        }
    }

    private LoQueLeeLaPersona() {}

    /** Solo si hay hechos aprobados y ninguno quedo reservado: una sola duda alcanza para el texto neutro. */
    public static boolean seExplica(List<Texto> textos) {
        var hechos = textos.stream()
                .filter(t -> t.tipo() == Tipo.HECHOS && t.aprobado())
                .toList();
        return !hechos.isEmpty() && hechos.stream().allMatch(t -> t.relacion() == Relacion.NINGUNA);
    }

    /** Que la medida se pueda avisar: hechos aprobados y ninguno esperando revision. */
    public static boolean sePuedeAvisar(List<Texto> textos) {
        return textos.stream().anyMatch(t -> t.tipo() == Tipo.HECHOS && t.aprobado())
                && textos.stream().noneMatch(Texto::porRevisar);
    }

    /** Los aprobados, del mas viejo al mas nuevo; ninguno si el caso no se explica. */
    public static List<Texto> visibles(List<Texto> textos) {
        return seExplica(textos) ? textos.stream().filter(Texto::aprobado).toList() : List.of();
    }

    public static String causal(String causal, List<Texto> textos) {
        return seExplica(textos) ? causal : SIN_CAUSAL;
    }

    /** El motivo de catalogo en palabras claras. Una causal nueva se lee neutra hasta que alguien le escriba el suyo. */
    public static String motivo(String causal, List<Texto> textos) {
        return Optional.of(causal)
                .filter(c -> seExplica(textos))
                .flatMap(CausalDeMedida::del)
                .map(c -> switch (c) {
                    case CUENTA_COMPROMETIDA -> "Creemos que otra persona pudo entrar a tu cuenta.";
                    case FRAUDE_CON_EVIDENCIA ->
                        "Encontramos operaciones en tu cuenta que podrian ser un engano a otras personas.";
                    case ABUSO_CONTRA_PARTICIPANTES ->
                        "Recibimos avisos de un trato indebido hacia otras personas desde tu cuenta.";
                    case CUENTA_DUPLICADA_O_DE_TERCERO -> "Tu cuenta parece estar repetida o a nombre de otra persona.";
                })
                .orElse(NEUTRO);
    }
}
