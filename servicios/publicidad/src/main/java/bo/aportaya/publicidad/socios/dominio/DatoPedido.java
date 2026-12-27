package bo.aportaya.publicidad.socios.dominio;

import java.util.Collection;
import java.util.stream.Collectors;

/**
 * Lo que el oficial de cumplimiento puede pedir antes de decidir (E7, CU-143). Lista cerrada: quien carga lee que tiene que
 * traer, nunca por que (deber de reserva).
 */
public enum DatoPedido {
    DOCUMENTO_DE_IDENTIDAD("documento de identidad vigente"),
    FECHA_DE_NACIMIENTO("fecha de nacimiento, con respaldo"),
    DOMICILIO("comprobante de domicilio"),
    CONSTITUCION("documento de constitucion de la empresa"),
    ACTIVIDAD("detalle de la actividad del negocio");

    private final String texto;

    DatoPedido(String texto) {
        this.texto = texto;
    }

    /** El motivo con que queda observado el expediente. */
    public static String motivo(Collection<DatoPedido> pedidos) {
        return "Faltan datos para terminar la revision: "
                + pedidos.stream().distinct().sorted().map(d -> d.texto).collect(Collectors.joining(", ")) + ".";
    }
}
