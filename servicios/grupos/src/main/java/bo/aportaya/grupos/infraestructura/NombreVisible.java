package bo.aportaya.grupos.infraestructura;

/**
 * El nombre con que se ve a una persona en su grupo. Una sola definicion, para la lista y para buscar a quien transferirle.
 */
public final class NombreVisible {

    /** Del participante {@code p}: el alias, o el nombre con que pidio entrar a ese grupo. */
    public static final String DE_P =
            """
            coalesce(p.alias, (SELECT s.nombre_visible FROM grupos.solicitud_ingreso s
                                WHERE s.grupo_id = p.grupo_id AND s.usuario_id = p.usuario_id
                                  AND s.nombre_visible IS NOT NULL
                                ORDER BY s.fecha_solicitud DESC LIMIT 1))""";

    private NombreVisible() {}

    /**
     * Para comparar: «Ana», «ANA», « ana » y «Aná» son el mismo nombre. Solo letras y numeros, sin tildes; si no queda ninguno,
     * el texto como esta. Se compara con {@code COLLATE "C"} para que de lo mismo en cualquier base: ahi {@code lower} no toca
     * «Á», y por eso primero se separa la tilde de la letra. {@code expresion} es SQL escrito en el codigo, nunca lo que escribio una persona.
     */
    public static String comparable(String expresion) {
        return """
                (SELECT coalesce(nullif(lower(regexp_replace(
                                 translate(normalize(n.texto, NFKD), 'øØłŁđĐı', 'oOlLdDi'), '[^A-Za-z0-9]', '', 'g')), ''),
                                 btrim(n.texto))
                   FROM (SELECT (%s) COLLATE "C" AS texto) n)"""
                .formatted(expresion);
    }
}
