package bo.aportaya.plataforma.web.errores;

/** Lo que se mira en la cadena de causas de una falla. */
final class CausasDeLaFalla {

    private CausasDeLaFalla() {}

    static Throwable raiz(Throwable falla) {
        Throwable actual = falla;
        while (actual.getCause() != null && actual.getCause() != actual) {
            actual = actual.getCause();
        }
        return actual;
    }

    /** Quien pedia dejo de escuchar mientras se le contestaba: no es una falla del servicio. */
    static boolean seFueElCliente(Throwable falla) {
        for (Throwable causa = falla; causa != null && causa.getCause() != causa; causa = causa.getCause()) {
            String tipo = causa.getClass().getSimpleName();
            if ("ClientAbortException".equals(tipo) || "AsyncRequestNotUsableException".equals(tipo)) {
                return true;
            }
        }
        return false;
    }
}
