package bo.aportaya.publicidad.socios.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Un control en listas que encontro algo, tal como lo mira quien decide el alta (E7, R-PUB-35). Sigue aca aunque la persona
 * ya no sea duena ni representante: una coincidencia no se borra cambiando a quien coincide.
 */
public record ControlEnListas(
        UUID cribadoId,
        boolean delNegocio,
        String nombre,
        Estado estado,
        boolean vigente,
        OffsetDateTime hechoEn,
        OffsetDateTime resueltoEn,
        OffsetDateTime liberadoEn) {

    public enum Estado {
        SIN_RESOLVER,
        CONFIRMADA,
        LIBERADA,
        DESCARTADA
    }

    /** Lo que se controlo, para anotarlo. {@code representanteId} nulo en el control de un beneficiario final. */
    public record Nuevo(
            UUID socioId,
            UUID cribadoId,
            boolean delNegocio,
            String nombre,
            String documento,
            UUID representanteId,
            String resultado,
            boolean listasSimuladas) {}
}
