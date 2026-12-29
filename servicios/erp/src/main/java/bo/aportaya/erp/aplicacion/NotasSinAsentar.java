package bo.aportaya.erp.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** R-CTB-61: la base frena el cierre del mes con una nota de credito sin asentar; aca se dice que hacer. */
final class NotasSinAsentar {

    private static final String REGLA = "R-CTB-61";

    private NotasSinAsentar() {}

    static RuntimeException traducir(RuntimeException causa) {
        for (Throwable e = causa; e != null; e = e.getCause()) {
            if (e.getMessage() != null && e.getMessage().contains(REGLA)) {
                return new ErrorDeNegocio(
                        CodigoError.de(100, 13),
                        "Quedan notas de credito de ese mes sin asentar: se resuelven antes de cerrarlo.");
            }
        }
        return causa;
    }
}
