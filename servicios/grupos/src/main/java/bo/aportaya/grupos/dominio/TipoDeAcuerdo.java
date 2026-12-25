package bo.aportaya.grupos.dominio;

/**
 * Los tipos que el modelo admite, y solo esos.
 *
 * <p><b>Divergencia declarada con el caso de uso.</b> CU-63 nombra {@code TRASPASO_CUPO} y
 * {@code DISOLUCION}. El {@code .puml} —que manda sobre el flujo, contrato §1— dice otra cosa: llevan
 * sufijo, y el traspaso no tiene tipo propio. Se usan los del modelo; renombrarlos seria inventar un
 * enum que la base rechaza.
 *
 * <p>El grupo solo vota dos cosas (H3.S4.M5/M6, 2026-12-10): el reemplazo por invitacion de un participante
 * y la disolucion anticipada. Se retiraron la condonacion de mora por voto, la expulsion y los cambios de fecha,
 * monto y reglamento: la mora se resuelve por expediente con descargo y apelacion (regla 91.4), no por mayoria,
 * y las reglas del grupo no cambian despues de aceptadas.
 *
 * <p>{@code PERMUTA_TURNOS} y {@code REPETIR_SORTEO} se retiraron (R11H9-05, 2026-12-02): en el
 * modelo unico el orden de cobro sale de la calificacion al iniciar (ADR-059) y nada ejecuta una
 * permuta ni un sorteo repetido. Votarlos era aprobar algo que no pasa.
 */
public enum TipoDeAcuerdo {
    ADMISION_REEMPLAZO,
    DISOLUCION_ANTICIPADA;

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
            case "TRASPASO_CUPO" -> ADMISION_REEMPLAZO;
            case "DISOLUCION" -> DISOLUCION_ANTICIPADA;
            default -> valueOf(valor);
        };
    }

    /** El nombre del contrato para este tipo: la vuelta de {@link #deContrato(String)}. */
    public String aContrato() {
        return switch (this) {
            case ADMISION_REEMPLAZO -> "TRASPASO_CUPO";
            case DISOLUCION_ANTICIPADA -> "DISOLUCION";
        };
    }
}
