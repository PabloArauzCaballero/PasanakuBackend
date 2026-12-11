package bo.aportaya.identidad.aplicacion;

/**
 * F1.L4.M13 · el margen de tiempo de las rutas publicas que no pueden decir si un dato ya tiene cuenta. La respuesta del
 * alta y la del codigo de correo tardan LO MISMO exista o no la cuenta: lo que sobra del trabajo real se espera hasta
 * este piso (de configuracion: {@code aportaya.identidad.sin-enumeracion.piso-ms}). 0 = sin espera (pruebas).
 */
public final class PisoDeRespuesta {

    public static final PisoDeRespuesta NINGUNO = new PisoDeRespuesta(0);

    private final long milisegundos;

    public PisoDeRespuesta(long milisegundos) {
        if (milisegundos < 0) {
            throw new IllegalStateException("aportaya.identidad.sin-enumeracion.piso-ms no puede ser negativo");
        }
        this.milisegundos = milisegundos;
    }

    /** Marca el inicio del trabajo (reloj monotonico: no lo mueve un cambio de hora). */
    public long iniciar() {
        return System.nanoTime();
    }

    /** Espera lo que falte para llegar al piso desde {@code inicio}. Si ya paso, no espera. */
    public void completar(long inicio) {
        long faltaNs = milisegundos * 1_000_000L - (System.nanoTime() - inicio);
        if (faltaNs <= 0) {
            return;
        }
        try {
            Thread.sleep(faltaNs / 1_000_000L, (int) (faltaNs % 1_000_000L));
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
        }
    }
}
