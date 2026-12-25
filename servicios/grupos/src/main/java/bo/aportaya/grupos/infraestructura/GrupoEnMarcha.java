package bo.aportaya.grupos.infraestructura;

/**
 * Si un grupo ya empezo. Sale de los periodos y no solo del estado: iniciar deja al grupo {@code CONFORMADO} con el periodo 1 abierto
 * y nadie lo pasa a {@code EN_CURSO}. El mismo criterio que {@link RetiroRepositorio#cicloDe}.
 */
public final class GrupoEnMarcha {

    private GrupoEnMarcha() {}

    /** Con {@code g} como alias de {@code grupos.grupo}. Tambien es cierto para uno que empezo y ya termino. */
    public static final String YA_EMPEZO =
            """
            (g.estado IN ('ACTIVO', 'EN_CURSO')
              OR EXISTS (SELECT 1 FROM grupos.periodo ini WHERE ini.grupo_id = g.id
                            AND ini.estado NOT IN ('PROGRAMADO', 'CANCELADO')))""";

    /** Empezo y sigue: los tres estados que {@code CalendarioDelGrupoRepositorio} trata como en curso. */
    public static final String EN_CURSO = "(g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO') AND " + YA_EMPEZO + ")";
}
