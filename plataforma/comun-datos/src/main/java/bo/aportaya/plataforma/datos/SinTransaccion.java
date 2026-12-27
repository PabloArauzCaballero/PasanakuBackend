package bo.aportaya.plataforma.datos;

/**
 * Se intento fijar el contexto de fila sin una transaccion abierta.
 *
 * <p>Importa porque {@code SET LOCAL} fuera de una transaccion **no hace nada** y
 * PostgreSQL solo avisa con un WARNING: la consulta correria sin politica de fila y
 * devolveria filas de todos los usuarios, sin error y sin rastro.
 *
 * <p>Es un defecto del servicio, no una regla que la persona pueda cumplir: por eso no es {@code ErrorDeDominio}, que sale
 * como 422 con su mensaje a la vista. Sale como 500 {@code AP-INT-01} sin contar nada, y el detalle queda en la bitacora.
 */
public class SinTransaccion extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    public SinTransaccion() {
        super("conContexto exige una transaccion abierta: SET LOCAL fuera de una transaccion no fija nada");
    }
}
