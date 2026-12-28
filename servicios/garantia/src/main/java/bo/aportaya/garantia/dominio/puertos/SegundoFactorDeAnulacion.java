package bo.aportaya.garantia.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.UUID;

/** CU-25 · si quien confirma la anulacion confirmo ESTA con su segundo factor. La evidencia la emite {@code identidad}. */
public interface SegundoFactorDeAnulacion {

    boolean confirma(String evidencia, UUID usuarioId, UUID expedienteId, Dinero monto);
}
