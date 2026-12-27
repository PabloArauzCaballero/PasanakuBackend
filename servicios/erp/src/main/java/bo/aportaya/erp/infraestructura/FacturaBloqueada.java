package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Una factura leida bajo su candado, con lo pagado, las personas y las anulaciones ya resueltas. */
public record FacturaBloqueada(
        UUID id,
        LocalDate emision,
        UUID centroCostoId,
        UUID cuentaGastoId,
        BigDecimal monto,
        String moneda,
        BigDecimal montoPagado,
        String estado,
        boolean anulacionPendiente,
        boolean esperaSegunda,
        Personas personas) {

    /** Pedida o confirmada: mientras tanto no se aprueba ni se paga. */
    public boolean conAnulacion() {
        return anulacionPendiente || "ANULADA".equals(estado);
    }

    /** Quien hizo cada paso. Nulo: no consta. */
    public record Personas(
            UUID cargo,
            UUID pidioLaOrden,
            UUID dioDeAltaAlProveedor,
            UUID aprobo,
            UUID dioLaSegunda,
            boolean tieneOrden) {

        /** Si falta alguna, no hay como probar que sean personas distintas: comparar con un nulo da siempre que si. */
        public boolean constan() {
            return cargo != null && dioDeAltaAlProveedor != null && (!tieneOrden || pidioLaOrden != null);
        }
    }
}
