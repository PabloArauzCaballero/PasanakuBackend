package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;

/**
 * F3.S1.M6 · lo que un participante le debe al fondo de garantia por una cobertura (subrogacion, H3.S3.M3). El dueño
 * es {@code garantia}; este servicio no lee su base (regla 98.1.1). Contrato:
 * {@code deudaConElFondo(participanteId, moneda) → Dinero} (cero si no debe), o vacio si el dueño no pudo responder:
 * vacio NUNCA se lee como «no debe».
 *
 * <p>Estado: probado contra un doble en tres niveles; falta el adaptador HTTP real y su pacto.
 */
public interface DeudaConElFondo {

    Optional<Dinero> deudaConElFondo(UUID participanteId, Moneda moneda);
}
