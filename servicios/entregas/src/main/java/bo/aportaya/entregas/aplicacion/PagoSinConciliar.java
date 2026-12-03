package bo.aportaya.entregas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * AP-CU28-22 · R10-43 (REV-10, 9.ª pasada): una orden anterior de la entrega, ya CANCELADA o RECHAZADA, tiene un pago
 * informado por el proveedor con su incidencia abierta. Es un conflicto (409): hasta que una persona concilie ese pago y
 * resuelva la incidencia, emitir otra orden puede pagar dos veces la misma entrega.
 */
public class PagoSinConciliar extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public static final CodigoError CODIGO = CodigoError.de(28, 22);

    public PagoSinConciliar() {
        super(
                CODIGO,
                "El proveedor informo el pago de una orden anterior de esta entrega y todavia no se concilio: no se"
                        + " emite otra orden hasta resolver esa incidencia.");
    }
}
