package bo.aportaya.grupos.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-65 · lo que ve quien se fue de un grupo mientras espera lo que aporto. */
public record MiRetiroDeGrupo(
        UUID solicitudId,
        UUID grupoId,
        String grupo,
        OffsetDateTime solicitadoEn,
        Estado estado,
        Optional<Dinero> estimado,
        Optional<LocalDate> desde) {

    public enum Estado {
        ESPERA_AL_CIERRE,
        EN_REPARTO,
        SIN_DEVOLUCION
    }
}
