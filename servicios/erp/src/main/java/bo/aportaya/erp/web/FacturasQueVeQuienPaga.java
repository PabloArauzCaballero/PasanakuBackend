package bo.aportaya.erp.web;

import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-103 · Quien solo paga lee lo aprobado y lo ya pagado (que puede tener que anular): ni lo que espera aprobacion ni lo
 * anulado son trabajo de Tesoreria. Quien carga facturas o tiene reportes las ve todas.
 *
 * <p>Quien solo da la segunda firma (CU-211) ve las que la piden, antes y despues de firmarlas, y ninguna otra: ni en la
 * lista ni pidiendo sus pagos o su archivo por el identificador.
 */
final class FacturasQueVeQuienPaga {

    private static final List<String> APROBADAS = List.of("APROBADA", "PAGADA_PARCIAL", "PAGADA");

    private FacturasQueVeQuienPaga() {}

    static boolean soloLasDeSegundaFirma(SesionDeLaPeticion sesion) {
        var permisos = sesion.permisos();
        return permisos.contains(PermisosDeContabilidad.COMPRA_GRANDE)
                && !permisos.contains(PermisosDeContabilidad.CUENTAS_POR_PAGAR)
                && !permisos.contains(PermisosDeContabilidad.PAGAR)
                && !permisos.contains(PermisosDeContabilidad.REPORTES);
    }

    /** Para lo que se pide de una factura puntual: si no es de las suyas, para quien firma no existe. */
    static void exigirQueLeToque(UUID facturaId, ConsultarListadosDeErp listados, SesionDeLaPeticion sesion) {
        if (soloLasDeSegundaFirma(sesion)) {
            listados.exigirQuePidaSegundaFirma(facturaId, sesion.actual());
        }
    }

    /** Los estados que se listan, o vacio si pidio solo estados que no le tocan. */
    static Optional<List<String>> estados(List<String> pedidos, SesionDeLaPeticion sesion) {
        var permisos = sesion.permisos();
        if (permisos.contains(PermisosDeContabilidad.CUENTAS_POR_PAGAR)
                || permisos.contains(PermisosDeContabilidad.REPORTES)
                || soloLasDeSegundaFirma(sesion)) {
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
