package bo.aportaya.erp.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * Las reglas de R-CTB-18 viven en la base, que las evalua bajo su candado; cada rechazo trae un codigo
 * ({@code R-CTB-18/…}) y aca se lo dice con palabras. Asi la regla se escribe una sola vez.
 */
enum RechazoDeAnulacion {
    NO_EXISTE(1, "Ese documento no existe, o ya nacio anulado."),
    YA_PEDIDA(2, "Ese documento ya tiene una anulacion pedida o confirmada."),
    CON_MOVIMIENTOS(
            3,
            "Tiene pagos o cobros vigentes, una nota de credito, o un pago que falta volver a cargar: asi no se anula."),
    MISMA_PERSONA(4, "La confirma otra persona que quien la pidio o intervino en el documento."),
    FALTAN_DATOS(
            5,
            "Falta el motivo; en un pago o un cobro, tambien el caso y, si el dinero volvio, el numero de la devolucion."),
    ANULADO(7, "El documento esta anulado o tiene una anulacion pedida."),
    CORRECCION(8, "Solo se vuelve a cargar una factura anulada, del mismo proveedor y numero."),
    DEVOLUCION_REPETIDA(10, "Ese numero de devolucion ya respalda otra anulacion."),
    SIN_AUTOR(
            11,
            "No consta quien cargo la factura, abrio la cuenta o registro el cobro: asi no se sabe si confirma otra persona."),
    YA_CORREGIDO(12, "Ese pago ya es la correccion de otro: no se corrige dos veces."),
    LO_PIDE_OTRA(13, "Quien registro el pago no pide corregirlo, salvo que deje dicho que no hay otra persona.");

    private final int numero;
    private final String texto;

    RechazoDeAnulacion(int numero, String texto) {
        this.numero = numero;
        this.texto = texto;
    }

    ErrorDeNegocio error() {
        return new ErrorDeNegocio(CodigoError.de(210, numero), texto);
    }

    /** El rechazo de la base con sus palabras; cualquier otro fallo queda como esta. */
    static RuntimeException traducir(RuntimeException causa) {
        for (Throwable e = causa; e != null; e = e.getCause()) {
            for (RechazoDeAnulacion rechazo : values()) {
                if (e.getMessage() != null && e.getMessage().contains("R-CTB-18/" + rechazo.name() + ":")) {
                    return rechazo.error();
                }
            }
        }
        return causa;
    }
}
