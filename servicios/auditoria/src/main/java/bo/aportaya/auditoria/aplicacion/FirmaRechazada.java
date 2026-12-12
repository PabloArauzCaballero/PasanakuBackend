package bo.aportaya.auditoria.aplicacion;

/**
 * The signed record was refused before touching the database: missing secret, wrong signature or {@code emitidoEn}
 * outside the window. The web layer answers 401 without saying which, so a caller cannot probe the reason.
 */
public final class FirmaRechazada extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public FirmaRechazada() {
        super("Registro de operacion con firma rechazada", null, false, false);
    }
}
