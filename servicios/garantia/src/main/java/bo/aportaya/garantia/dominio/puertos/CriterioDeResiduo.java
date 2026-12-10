package bo.aportaya.garantia.dominio.puertos;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * F3.S3.M6 · con que criterio se asigna el residuo de un reparto: nivel de puntualidad (lo sabe reputacion) y orden del
 * sorteo del grupo (lo sabe grupos). {@code garantia} no lee esas bases (regla 98.1): lo pide.
 *
 * <p>Vacio = el dueno no respondio. Quien pregunta NO cierra el fondo: el residuo no se asigna a ojo.
 */
public interface CriterioDeResiduo {

    record Criterio(int nivel, int ordenDeSorteo) {}

    Optional<Map<UUID, Criterio>> de(UUID grupoId, Collection<UUID> participantes);
}
