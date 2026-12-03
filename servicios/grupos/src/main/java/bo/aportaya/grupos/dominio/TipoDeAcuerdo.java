package bo.aportaya.grupos.dominio;

/**
 * Los tipos que el modelo admite, y solo esos.
 *
 * <p><b>Divergencia declarada con el caso de uso.</b> CU-63 nombra
 * {@code CONDONACION}, {@code EXPULSION}, {@code TRASPASO_CUPO} y {@code DISOLUCION}. El
 * {@code .puml} —que manda sobre el flujo, contrato §1— dice otra cosa: llevan sufijo, y
 * el traspaso no tiene tipo propio. Se usan los del modelo; renombrarlos seria inventar un
 * enum que la base rechaza.
 *
 * <p>{@code PERMUTA_TURNOS} y {@code REPETIR_SORTEO} se retiraron (R11H9-05, 2026-12-02): en el
 * modelo unico el orden de cobro sale de la calificacion al iniciar (ADR-059) y nada ejecuta una
 * permuta ni un sorteo repetido. Votarlos era aprobar algo que no pasa.
 */
public enum TipoDeAcuerdo {
    ADMISION_REEMPLAZO,
    CAMBIO_FECHA_COBRO,
    CAMBIO_MONTO,
    CAMBIO_REGLAMENTO,
    CONDONACION_MORA,
    DISOLUCION_ANTICIPADA,
    EXPULSION_PARTICIPANTE;

    /**
     * El tipo del modelo para un valor del contrato OpenAPI.
     *
     * <p>El contrato conserva los nombres de CU-63 y el modelo los suyos (ver arriba): la
     * traduccion vive aca, en un solo lugar. {@code TRASPASO_CUPO} se vota como
     * {@code ADMISION_REEMPLAZO}, el tipo del modelo mas cercano: el modelo no tiene uno
     * propio para el traspaso (decision del equipo, 2026-10-03).
     */
    public static TipoDeAcuerdo deContrato(String valor) {
        return switch (valor) {
            case "CONDONACION" -> CONDONACION_MORA;
            case "EXPULSION" -> EXPULSION_PARTICIPANTE;
            case "TRASPASO_CUPO" -> ADMISION_REEMPLAZO;
            case "DISOLUCION" -> DISOLUCION_ANTICIPADA;
            default -> valueOf(valor);
        };
    }

    /**
     * Si el afectado es parte interesada, su voto no pondera.
     *
     * <p>No es desconfianza: es que nadie decide sobre su propia expulsion ni sobre
     * la condonacion de su propia mora, y dejarlo votar convertiria el quorum en una
     * formalidad en los dos casos donde mas importa.
     */
    public boolean tieneParteInteresada() {
        return this == EXPULSION_PARTICIPANTE || this == CONDONACION_MORA;
    }

    /** El nombre del contrato para este tipo: la vuelta de {@link #deContrato(String)}. */
    public String aContrato() {
        return switch (this) {
            case CONDONACION_MORA -> "CONDONACION";
            case EXPULSION_PARTICIPANTE -> "EXPULSION";
            case ADMISION_REEMPLAZO -> "TRASPASO_CUPO";
            case DISOLUCION_ANTICIPADA -> "DISOLUCION";
            default -> name();
        };
    }
}
