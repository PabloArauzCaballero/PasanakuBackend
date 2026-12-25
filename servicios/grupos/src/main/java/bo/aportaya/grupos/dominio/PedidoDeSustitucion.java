package bo.aportaya.grupos.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Lo que una persona pidió: cambiar a quién administra un grupo. Lo aprueba otra, y no se reescribe (R-GRP-23). */
public record PedidoDeSustitucion(
        UUID id,
        UUID grupoId,
        UUID salienteParticipanteId,
        UUID entranteParticipanteId,
        UUID clave,
        String motivo,
        UUID solicitadaPor,
        OffsetDateTime solicitadaEn,
        UUID correlacionId,
        Optional<UUID> rechazadaPor,
        OffsetDateTime venceEn) {

    public boolean vencioAl(OffsetDateTime momento) {
        return !venceEn.isAfter(momento);
    }
}
