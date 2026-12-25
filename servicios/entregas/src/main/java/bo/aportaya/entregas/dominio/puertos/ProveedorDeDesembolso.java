package bo.aportaya.entregas.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;
import java.util.UUID;

/**
 * F3.S2.M2 · el contrato con el proveedor que ejecuta el desembolso (regla 65): lo que {@code entregas} consume, no
 * como lo implementa el otro lado. El proveedor avisa el desenlace con un mensaje FIRMADO (HMAC-SHA256 sobre
 * {@code timestamp + "." + cuerpoCrudo}, ver {@code FirmaDelAvisoDeDesembolso}); ninguna persona lo anota (F1.L2.M05).
 *
 * <p>El formato del cuerpo es del proveedor: lo traduce este puerto, de modo que el caso de uso no cambia cuando se
 * enchufe el real. Hoy solo existe un DOBLE declarado ({@code ProveedorDeDesembolsoSimulado}); el adaptador real no
 * existe hasta que se contrate (D30: beta con pagos simulados) y la integracion real sigue pendiente de verificar.
 */
public interface ProveedorDeDesembolso {

    /** El secreto compartido con el proveedor; vacio si no esta configurado (entonces todo aviso se rechaza). */
    Optional<String> secretoDeFirma();

    /** Traduce el cuerpo crudo del aviso; {@link AvisoIlegible} si no cumple el contrato. */
    AvisoDelProveedor interpretar(String cuerpoCrudo) throws AvisoIlegible;

    /**
     * Lo que el proveedor afirma. {@code eventoId} identifica el aviso para deduplicarlo; {@code monto} es lo que dice
     * haber pagado (con su moneda, regla 91.1.2). Con {@link Tipo#DEVOLUCION} la plata de la orden VOLVIO: {@code monto} es lo
     * que volvio, {@code referencia} la de la devolucion y {@code codigoError} por que.
     */
    record AvisoDelProveedor(
            String eventoId,
            UUID ordenId,
            boolean exitoso,
            String referencia,
            String codigoError,
            String mensaje,
            Dinero monto,
            Tipo tipo) {}

    enum Tipo {
        PAGO,
        DEVOLUCION
    }

    final class AvisoIlegible extends Exception {
        public AvisoIlegible(String motivo) {
            super(motivo);
        }
    }
}
