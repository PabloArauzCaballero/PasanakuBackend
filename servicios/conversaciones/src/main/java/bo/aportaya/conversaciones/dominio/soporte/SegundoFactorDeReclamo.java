package bo.aportaya.conversaciones.dominio.soporte;

import java.math.BigDecimal;
import java.util.UUID;

/** CU-162 · si quien confirma lo confirmo ESTO con su segundo factor. La evidencia la emite {@code identidad}. */
public interface SegundoFactorDeReclamo {

    boolean confirma(String evidencia, UUID usuarioId, UUID reclamoId, BigDecimal monto, String moneda);
}
