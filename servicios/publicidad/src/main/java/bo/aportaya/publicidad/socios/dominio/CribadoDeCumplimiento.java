package bo.aportaya.publicidad.socios.dominio;

import java.util.Optional;
import java.util.UUID;

/**
 * Puerto hacia {@code cumplimiento.cribarContraparte} (CU-143 paso 5). La razon social y el NIT viajan en el cuerpo y no
 * se persisten alla; la clave de idempotencia es la del pedido (la repetida devuelve el mismo cribado). Vacio = no
 * respondio (falla cerrado: 503 AP-CU143-08 y nada cambia).
 */
public interface CribadoDeCumplimiento {

    record Pedido(UUID socioId, String razonSocial, String nit, UUID representanteUsuarioId) {}

    record Cribado(UUID cribadoId, String resultado) {}

    Optional<Cribado> cribar(Pedido pedido, String claveDeIdempotencia);
}
