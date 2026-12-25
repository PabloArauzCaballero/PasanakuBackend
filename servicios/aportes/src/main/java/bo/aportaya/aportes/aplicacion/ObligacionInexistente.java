package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * AP-CU21-20 · aportes busco la obligacion y no esta. Lleva codigo propio para que quien pregunta no lo confunda con un
 * 404 de otra cosa (una ruta que falta, un intermediario): creerle a ese da por saldada una cuota que se debe.
 */
public final class ObligacionInexistente extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public ObligacionInexistente() {
        super(CodigoError.de(21, 20), "Esa obligacion no existe.");
    }
}
