package bo.aportaya.erp.aplicacion;

import java.util.List;

/** Los estados por los que puede filtrar cada listado del ERP. */
final class EstadosDeListado {

    static final List<String> ESTADOS_PRESUPUESTO = List.of("BORRADOR", "APROBADO", "CERRADO");
    static final List<String> ESTADOS_PROVEEDOR = List.of("ACTIVO", "BLOQUEADO", "INACTIVO");
    static final List<String> ESTADOS_ORDEN =
            List.of("BORRADOR", "APROBADA", "RECIBIDA_PARCIAL", "RECIBIDA_TOTAL", "CANCELADA");
    static final List<String> ESTADOS_FACTURA =
            List.of("REGISTRADA", "APROBADA", "PAGADA_PARCIAL", "PAGADA", "ANULADA");
    static final List<String> ESTADOS_CUENTA =
            List.of("PENDIENTE", "COBRADA_PARCIAL", "COBRADA", "INCOBRABLE", "ANULADA", "ACREDITADA");
    static final List<String> ESTADOS_ACTIVO = List.of("ACTIVO", "DADO_DE_BAJA", "VENDIDO");

    private EstadosDeListado() {}
}
