package bo.aportaya.erp.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * El libro no deja cerrar un mes si una cuenta tiene guardado un saldo distinto del que suman sus lineas (R-CTB-22). Salta en la
 * base al sellar, igual que {@link AsientosSinPeriodo}, y se la reconoce tambien por el nombre de su funcion.
 */
final class SaldosDistintosDelMayor {

    private static final String REGLA = "fn_ctb_cierre_con_saldos_del_mayor";

    private SaldosDistintosDelMayor() {}

    static RuntimeException traducir(RuntimeException causa) {
        for (Throwable e = causa; e != null; e = e.getCause()) {
            if (e.getMessage() != null && e.getMessage().contains(REGLA)) {
                return new ErrorDeNegocio(
                        CodigoError.de(100, 12),
                        "Una cuenta contable tiene un saldo distinto del que da el libro: se revisa antes de cerrar.");
            }
        }
        return causa;
    }
}
