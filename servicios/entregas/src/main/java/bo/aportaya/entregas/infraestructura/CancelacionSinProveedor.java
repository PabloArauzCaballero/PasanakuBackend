package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * R10-23 · el adaptador de produccion mientras no exista la integracion con el proveedor de pagos (P-14): no hay a quien
 * pedirle la cancelacion, asi que la respuesta es siempre {@code DESCONOCIDA}. Falla cerrado: una orden que llego al
 * proveedor queda ANULACION_PENDIENTE y la entrega no admite otra orden hasta que el proveedor confirme. Las ordenes que
 * nunca llegaron (el proveedor ya contesto un fallo) se anulan sin preguntarle.
 */
@Component
class CancelacionSinProveedor implements CancelacionDeDesembolso {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(CancelacionSinProveedor.class);

    @Override
    public Respuesta cancelar(UUID ordenId, UUID proveedorId, String claveIdempotencia) {
        BITACORA.warn(
                "CU-28 · R10-23 sin integracion con el proveedor (P-14): la anulacion de orden={} queda pendiente",
                ordenId);
        return Respuesta.desconocida();
    }
}
