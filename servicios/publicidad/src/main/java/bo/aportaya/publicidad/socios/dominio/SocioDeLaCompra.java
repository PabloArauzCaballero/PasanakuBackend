package bo.aportaya.publicidad.socios.dominio;

import java.util.Optional;
import java.util.UUID;

/**
 * CU-148 · el socio dueño de una compra a un aliado, para atribuir la retencion en nucleo ({@code socioComercialId} de
 * {@code EntradaRetencion}). La compra es dato propio de publicidad (regla 98.1.1). Vacio = compra sin socio o no leida.
 */
@FunctionalInterface
public interface SocioDeLaCompra {

    Optional<UUID> de(UUID compraId);

    /** Para quien no atribuye (el constructor anterior de {@code BilleteraPorHttp}). */
    static SocioDeLaCompra ninguno() {
        return compraId -> Optional.empty();
    }
}
