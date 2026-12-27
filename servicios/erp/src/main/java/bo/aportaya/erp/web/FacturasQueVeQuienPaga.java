package bo.aportaya.erp.web;

import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.List;
import java.util.Optional;

/**
 * CU-103 · Quien solo paga lee lo aprobado y lo ya pagado (que puede tener que anular): ni lo que espera aprobacion ni lo
 * anulado son trabajo de Tesoreria. Quien carga facturas o tiene reportes las ve todas.
 */
final class FacturasQueVeQuienPaga {

    private static final List<String> APROBADAS = List.of("APROBADA", "PAGADA_PARCIAL", "PAGADA");

    private FacturasQueVeQuienPaga() {}

    /** Los estados que se listan, o vacio si pidio solo estados que no le tocan. */
    static Optional<List<String>> estados(List<String> pedidos, SesionDeLaPeticion sesion) {
        var permisos = sesion.permisos();
        if (permisos.contains(PermisosDeContabilidad.CUENTAS_POR_PAGAR)
                || permisos.contains(PermisosDeContabilidad.REPORTES)) {
            return Optional.of(pedidos == null ? List.of() : pedidos);
        }
        if (pedidos == null || pedidos.isEmpty()) {
            return Optional.of(APROBADAS);
        }
        var visibles = pedidos.stream()
                .filter(e -> !"REGISTRADA".equals(e) && !"ANULADA".equals(e))
                .toList();
        return visibles.isEmpty() ? Optional.empty() : Optional.of(visibles);
    }
}
