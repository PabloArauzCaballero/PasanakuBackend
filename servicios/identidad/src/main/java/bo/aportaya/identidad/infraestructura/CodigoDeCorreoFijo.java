package bo.aportaya.identidad.infraestructura;

/**
 * El codigo de correo fijo de TEST (decision P2 de Pablo, 2026-12-04). El valor viene de la configuracion del
 * entorno, nunca del codigo. {@link #toString()} no lo muestra, para que no termine en un log por accidente
 * (regla 90.2.9).
 */
final class CodigoDeCorreoFijo implements GeneradorDeCodigoDeCorreo {

    private final String codigo;

    CodigoDeCorreoFijo(String codigo) {
        if (codigo == null || !codigo.matches("\\d{6}")) {
            // Sin el valor en el mensaje: si alguien carga una credencial por error, no queda en el log.
            throw new IllegalStateException(
                    "aportaya.verificacion-correo.codigo-fijo tiene que ser de seis digitos (0-9).");
        }
        this.codigo = codigo;
    }

    @Override
    public String nuevo() {
        return codigo;
    }

    /** En TEST con codigo fijo no se manda correo: quien prueba ya conoce el codigo. */
    @Override
    public boolean seEnviaPorCorreo() {
        return false;
    }

    @Override
    public String toString() {
        return "CodigoDeCorreoFijo[******]";
    }
}
