package bo.aportaya.publicidad.socios.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Una compra al socio vista desde su portal (CU-148, lado publicidad): una fila por compra y SIN totales (los importes
 * agregados salen del mayor en nucleo-financiero, regla 91.1.5). Del comprador no se guarda ni se muestra contacto.
 */
public record VentaDelSocio(
        UUID compraId,
        UUID publicacionId,
        String titulo,
        BigDecimal monto,
        String moneda,
        String estado,
        OffsetDateTime creadaEn,
        OffsetDateTime venceEn,
        OffsetDateTime entregadaEn,
        String sucursal,
        OffsetDateTime pagoRevertidoEn) {

    /**
     * El estado de la base al del contrato (brecha L1-B13): LIBERADA con motivo CANCELADA → CANCELADA; LIBERADA por
     * otro motivo → VENCIDA. PENDIENTE_RETENCION y RECHAZADA no son ventas y no se listan.
     */
    public static String estadoDelContrato(String estado, String motivoCierre) {
        if ("LIBERADA".equals(estado)) {
            return "CANCELADA".equals(motivoCierre) ? "CANCELADA" : "VENCIDA";
        }
        return estado;
    }
}
