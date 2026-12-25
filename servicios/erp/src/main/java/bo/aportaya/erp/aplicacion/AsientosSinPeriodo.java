package bo.aportaya.erp.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * El libro no deja cerrar un mes si le queda un asiento que ningun periodo contiene. Esa regla es de
 * {@code nucleo-financiero} y salta en la base al sellar: aca se la traduce a AP-CU100-10, que dice que hacer.
 *
 * <p>Se la reconoce por el nombre de su funcion y no por el codigo de la restriccion, que puede cambiar de numero.
 */
final class AsientosSinPeriodo {

    private static final String REGLA = "fn_ctb_cierre_sin_huecos";

    private AsientosSinPeriodo() {}

    static RuntimeException traducir(RuntimeException causa) {
        for (Throwable e = causa; e != null; e = e.getCause()) {
            if (e.getMessage() != null && e.getMessage().contains(REGLA)) {
                return new ErrorDeNegocio(
                        CodigoError.de(100, 10),
                        "Hay asientos de este ejercicio que ningun periodo contiene: falta abrir un periodo.");
            }
        }
        return causa;
    }
}
