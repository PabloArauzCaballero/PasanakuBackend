package bo.aportaya.conversaciones.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * Lo que el chat necesita saber de un socio y de un producto, y que es de publicidad (ADR-070 §2).
 *
 * <p>Contrato real: {@code GET /publicidad/socios/{socioId}} y {@code GET /publicidad/catalogo/{publicacionId}}
 * (publicidad 1.3.0), con timeout de 2 s y circuit breaker. Lo implementa el lote L1; mientras tanto, y en las
 * pruebas, un doble declarado en tres niveles (regla 65).
 */
public interface SociosDelMarketplace {

    /**
     * El socio si existe y esta ACTIVO; vacio si no existe o no esta activo (el que llama responde 404).
     *
     * @throws DependenciaNoDisponible si publicidad no respondio (falla cerrado, AP-CU151-03)
     */
    Optional<SocioVisible> socioActivo(UUID socioId);

    /**
     * Si la publicacion existe, esta publicada y es de ese socio.
     *
     * @throws DependenciaNoDisponible si publicidad no respondio
     */
    boolean publicacionDelSocio(UUID publicacionId, UUID socioId);

    /** Nombre publico y logo del socio; nunca su documento ni su contacto (regla 90.1.8). */
    record SocioVisible(UUID socioId, String nombrePublico, String logoUrl) {}
}
